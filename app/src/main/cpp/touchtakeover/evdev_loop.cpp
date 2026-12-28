#include "takeover_engine.h"

#include <android/log.h>
#include <cerrno>
#include <cstdio>
#include <cstring>
#include <dirent.h>
#include <fcntl.h>
#include <poll.h>
#include <sys/ioctl.h>
#include <time.h>
#include <unistd.h>

#define LOG_TAG "XGestureEvdev"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace xgesture::takeover {

namespace {

TakeoverState gState;
int64_t gLastSessionClock = 0;

void setNonBlocking(int fd) {
    if (fd < 0) return;
    int flags = fcntl(fd, F_GETFL, 0);
    if (flags >= 0) {
        fcntl(fd, F_SETFL, flags | O_NONBLOCK);
    }
}

int openBestTouchscreen(const std::vector<std::string>& devicePaths, std::string& outPath, PanelInfo& outPanel) {
    auto tryPath = [&](const std::string& path) -> int {
        int fd = open(path.c_str(), O_RDONLY | O_NONBLOCK | O_CLOEXEC);
        if (fd < 0) return -1;
        char name[128] = {0};
        if (ioctl(fd, EVIOCGNAME(sizeof(name) - 1), name) >= 0) {
            // Never open our own or another tool's virtual relay device
            if (strstr(name, "XGesture Relay") != nullptr ||
                strstr(name, "GMD Relay") != nullptr) {
                close(fd);
                return -1;
            }
        }
        PanelInfo info{};
        if (!inspectTouchDevice(fd, info)) {
            close(fd);
            return -1;
        }
        outPath = path;
        outPanel = info;
        return fd;
    };

    for (const auto& path : devicePaths) {
        if (path.empty() || path == "-p") continue;
        int fd = tryPath(path);
        if (fd >= 0) return fd;
    }

    // Auto-scan /dev/input/event*
    DIR* dir = opendir("/dev/input");
    if (!dir) return -1;
    int bestFd = -1;
    struct dirent* ent = nullptr;
    while ((ent = readdir(dir)) != nullptr) {
        if (strncmp(ent->d_name, "event", 5) != 0) continue;
        std::string fullPath = std::string("/dev/input/") + ent->d_name;
        int fd = tryPath(fullPath);
        if (fd >= 0) {
            bestFd = fd;
            break;
        }
    }
    closedir(dir);
    return bestFd;
}

void drainWakePipe(int readFd) {
    if (readFd < 0) return;
    char buf[64];
    while (read(readFd, buf, sizeof(buf)) > 0) {}
}

void releaseGrabLocked(TakeoverState& st) {
    if (!st.grabbed) return;
    if (st.touchForwarded && !st.touchCancelled) {
        sendPalmCancelSequenceLocked(st);
    }
    if (st.gateActive) {
        releaseGateLocked(st, /*allowReplay=*/false);
    }
    if (st.physicalFd >= 0) {
        if (ioctl(st.physicalFd, EVIOCGRAB, 0) < 0) {
            LOGW("EVIOCGRAB(0) failed: errno=%d", errno);
        }
    }
    st.grabbed = false;
    LOGI("Released EVIOCGRAB on %s", st.physicalPath.c_str());
    emitReadyStateLocked(st, /*force=*/false);
}

void maybeAcquireGrabLocked(TakeoverState& st) {
    if (!st.relayRequired || st.grabbed || st.fatalError || st.resyncing) return;
    if (!st.grabAllowed.load() || !st.relayRegistered) return;
    if (st.physicalFd < 0 || st.uinputFd < 0) return;
    if (st.activeSlotCount > 0 || st.frameHasEvents || st.gateActive) return;

    // Only grab when physical fd has no immediately readable events
    struct pollfd pfd{};
    pfd.fd = st.physicalFd;
    pfd.events = POLLIN;
    if (poll(&pfd, 1, 0) > 0) {
        return;
    }

    if (ioctl(st.physicalFd, EVIOCGRAB, 1) == 0) {
        st.grabbed = true;
        LOGI("Acquired EVIOCGRAB on %s", st.physicalPath.c_str());
        emitReadyStateLocked(st, /*force=*/false);
    } else {
        LOGW("EVIOCGRAB(1) failed: errno=%d (%s)", errno, strerror(errno));
    }
}

void cleanupSessionLocked(TakeoverState& st) {
    releaseGrabLocked(st);
    destroyRelayDevice(st.uinputFd);
    if (st.physicalFd >= 0) {
        close(st.physicalFd);
        st.physicalFd = -1;
    }
    if (st.outFd >= 0) {
        close(st.outFd);
        st.outFd = -1;
    }
    if (st.wakePipe[0] >= 0) {
        close(st.wakePipe[0]);
        st.wakePipe[0] = -1;
    }
    if (st.wakePipe[1] >= 0) {
        close(st.wakePipe[1]);
        st.wakePipe[1] = -1;
    }
    resetGateStateLocked(st);
    st.sessionActive = false;
    st.relayRegistered = false;
    st.grabbed = false;
    st.forwardingEnabled = true;
    st.lastEmittedReady = -1;
    st.lastEmittedRelay = -1;
}

}  // namespace

TakeoverState& globalState() {
    return gState;
}

int64_t nowMonotonicMs() {
    struct timespec ts{};
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return static_cast<int64_t>(ts.tv_sec) * 1000LL + static_cast<int64_t>(ts.tv_nsec) / 1000000LL;
}

void wakeLoopLocked(TakeoverState& st) {
    if (st.wakePipe[1] >= 0) {
        const char b = 'w';
        ssize_t ignored = write(st.wakePipe[1], &b, 1);
        (void)ignored;
    }
}

void writeControlLineLocked(TakeoverState& st, const char* line) {
    if (st.outFd < 0 || line == nullptr) return;
    const size_t len = strlen(line);
    if (len == 0) return;
    ssize_t n = write(st.outFd, line, len);
    if (n < 0) {
        if (errno == EPIPE || errno == ECONNRESET || errno == EBADF) {
            LOGW("outFd peer disconnected (errno=%d), stopping session", errno);
            st.stopRequested = true;
            wakeLoopLocked(st);
        }
    }
}

void emitOwnerLocked(TakeoverState& st) {
    char line[96];
    snprintf(line, sizeof(line), "xg-owner:%lld:%lld\n",
             static_cast<long long>(st.sessionId),
             static_cast<long long>(st.ownerGeneration.load()));
    writeControlLineLocked(st, line);
}

void advanceOwnerLocked(TakeoverState& st, bool emit) {
    st.ownerGeneration.fetch_add(1);
    if (emit) {
        emitOwnerLocked(st);
    }
}

void emitReadyStateLocked(TakeoverState& st, bool force) {
    const int ready = !st.grabAllowed.load() ? 3 : (st.relayRegistered ? 1 : 2);
    const int relay = (ready == 1 && st.grabbed) ? 1 : 0;
    if (!force && ready == st.lastEmittedReady && relay == st.lastEmittedRelay) {
        return;
    }
    st.lastEmittedReady = ready;
    st.lastEmittedRelay = relay;
    char line[96];
    snprintf(line, sizeof(line), "xg-ready:%d\nxg-relay:%d\n", ready, relay);
    writeControlLineLocked(st, line);
}

int64_t beginSession() {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    if (st.sessionActive) {
        pthread_mutex_unlock(&st.lock);
        return 0;
    }
    struct timespec ts{};
    clock_gettime(CLOCK_MONOTONIC, &ts);
    int64_t ns = static_cast<int64_t>(ts.tv_sec) * 1000000000LL + static_cast<int64_t>(ts.tv_nsec);
    if (ns <= gLastSessionClock) ns = gLastSessionClock + 1;
    gLastSessionClock = ns;

    st.sessionId = ns;
    st.sessionActive = true;
    st.stopRequested = false;
    st.fatalError = false;
    st.resyncing = false;
    st.grabbed = false;
    st.relayRegistered = false;
    st.forwardingEnabled = true;
    st.ownerGeneration.store(1);
    st.lastConfigGeneration = 0;
    st.gateCount = 0;
    st.currentSlot = 0;
    st.activeSlotMask = 0;
    st.prevActiveSlotMask = 0;
    st.activeSlotCount = 0;
    st.frameBufCount = 0;
    st.frameHasEvents = false;
    st.lastError.clear();
    st.physicalPath.clear();
    st.relayName.clear();
    st.lastEmittedReady = -1;
    st.lastEmittedRelay = -1;
    memset(st.keyState, 0, sizeof(st.keyState));
    for (int i = 0; i < kMaxSlots; ++i) {
        st.slots[i] = SlotState{};
    }
    resetGateStateLocked(st);
    pthread_mutex_unlock(&st.lock);
    return ns;
}

int runSession(const std::vector<std::string>& devicePaths, int outFd, bool relayRequired, int64_t session) {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    if (!st.sessionActive || session == 0 || session != st.sessionId) {
        pthread_mutex_unlock(&st.lock);
        return -1;
    }

    int dupOut = (outFd >= 0) ? dup(outFd) : -1;
    if (dupOut >= 0) {
        fcntl(dupOut, F_SETFD, FD_CLOEXEC);
        setNonBlocking(dupOut);
    }
    st.outFd = dupOut;
    st.relayRequired = relayRequired;

    if (pipe2(st.wakePipe, O_NONBLOCK | O_CLOEXEC) < 0) {
        st.lastError = "pipe2 failed";
        cleanupSessionLocked(st);
        pthread_mutex_unlock(&st.lock);
        return -2;
    }

    std::string physPath;
    PanelInfo panel{};
    int physFd = openBestTouchscreen(devicePaths, physPath, panel);
    if (physFd < 0) {
        st.lastError = "no supported touchscreen found";
        LOGE("%s", st.lastError.c_str());
        cleanupSessionLocked(st);
        pthread_mutex_unlock(&st.lock);
        return -3;
    }
    st.physicalFd = physFd;
    st.physicalPath = physPath;
    st.panel = panel;

    if (relayRequired) {
        int clockId = CLOCK_MONOTONIC;
        ioctl(physFd, EVIOCSCLOCKID, &clockId);

        RelayDeviceInfo relayInfo{};
        std::string err;
        if (!createRelayDevice(physFd, session, relayInfo, err)) {
            st.lastError = err;
            LOGE("createRelayDevice failed: %s", err.c_str());
            cleanupSessionLocked(st);
            pthread_mutex_unlock(&st.lock);
            return -4;
        }
        st.uinputFd = relayInfo.uinputFd;
        st.hasToolType = relayInfo.hasToolType;
        st.relayName = relayInfo.relayName;
    }

    // Send panel geometry header to App so it can build exact rotated panel gates immediately
    char header[256];
    snprintf(header, sizeof(header), "xg-panel:%d:%d:%d:%d:%s\n",
             st.panel.minX, st.panel.maxX, st.panel.minY, st.panel.maxY,
             st.physicalPath.c_str());
    writeControlLineLocked(st, header);
    emitOwnerLocked(st);
    emitReadyStateLocked(st, /*force=*/true);

    LOGI("Session %lld loop started on %s (relayRequired=%d)",
         static_cast<long long>(session), st.physicalPath.c_str(), relayRequired ? 1 : 0);

    while (!st.stopRequested && !st.fatalError) {
        if (!st.grabAllowed.load() || !st.relayRegistered) {
            if (st.grabbed) {
                releaseGrabLocked(st);
            }
        } else {
            maybeAcquireGrabLocked(st);
        }
        emitReadyStateLocked(st, /*force=*/false);

        const int wakeFd = st.wakePipe[0];
        const int pFd = st.physicalFd;
        const int pollTimeoutMs = st.gateActive ? 50 : 250;
        pthread_mutex_unlock(&st.lock);

        struct pollfd pfds[2];
        pfds[0].fd = wakeFd;
        pfds[0].events = POLLIN;
        pfds[1].fd = pFd;
        pfds[1].events = POLLIN;

        int pr = poll(pfds, 2, pollTimeoutMs);

        pthread_mutex_lock(&st.lock);
        if (st.stopRequested || st.fatalError) break;

        if (pr < 0) {
            if (errno == EINTR) continue;
            st.lastError = "poll failed";
            break;
        }

        if (pfds[0].revents & POLLIN) {
            drainWakePipe(st.wakePipe[0]);
        }

        const int64_t nowMs = nowMonotonicMs();

        if (pfds[1].revents & (POLLERR | POLLHUP | POLLNVAL)) {
            st.lastError = "physical touchscreen disconnected";
            LOGW("%s", st.lastError.c_str());
            break;
        }

        if (pfds[1].revents & POLLIN) {
            struct input_event evBuf[64];
            while (!st.stopRequested && !st.fatalError) {
                ssize_t n = read(st.physicalFd, evBuf, sizeof(evBuf));
                if (n < 0) {
                    if (errno == EAGAIN || errno == EWOULDBLOCK) break;
                    if (errno == EINTR) continue;
                    st.lastError = "evdev read failed";
                    st.fatalError = true;
                    break;
                }
                if (n == 0) break;
                const size_t count = static_cast<size_t>(n) / sizeof(struct input_event);
                for (size_t i = 0; i < count; ++i) {
                    handlePhysicalEventLocked(st, evBuf[i], nowMs);
                    if (st.fatalError || st.stopRequested) break;
                }
            }
        }

        checkTimeoutsLocked(st, nowMs);
    }

    const int exitCode = st.fatalError ? -5 : 0;
    LOGI("Session %lld loop exiting (code=%d, err=%s)",
         static_cast<long long>(session), exitCode, st.lastError.c_str());
    cleanupSessionLocked(st);
    pthread_mutex_unlock(&st.lock);
    return exitCode;
}

void stopSession() {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    st.stopRequested = true;
    releaseGrabLocked(st);
    wakeLoopLocked(st);
    pthread_mutex_unlock(&st.lock);
}

void setGrabAllowed(bool allowed) {
    TakeoverState& st = globalState();
    st.grabAllowed.store(allowed);
    pthread_mutex_lock(&st.lock);
    if (!allowed) {
        advanceOwnerLocked(st, /*emit=*/true);
        releaseGrabLocked(st);
    }
    emitReadyStateLocked(st, /*force=*/false);
    wakeLoopLocked(st);
    pthread_mutex_unlock(&st.lock);
}

void setRelayRegistered(int64_t session, bool registered) {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    if (st.sessionActive && (session == 0 || session == st.sessionId)) {
        st.relayRegistered = registered;
        if (!registered) {
            advanceOwnerLocked(st, /*emit=*/true);
            releaseGrabLocked(st);
        }
        emitReadyStateLocked(st, /*force=*/false);
        wakeLoopLocked(st);
    }
    pthread_mutex_unlock(&st.lock);
}

bool isGrabbed() {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    bool g = st.grabbed;
    pthread_mutex_unlock(&st.lock);
    return g;
}

void ackConsumer(int64_t session, int64_t ownerGen, int64_t checkpoint) {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    if (ownerCurrentLocked(st, session, ownerGen)) {
        if (st.checkpointPending && checkpoint >= st.checkpointSeq) {
            st.checkpointPending = false;
        }
    }
    pthread_mutex_unlock(&st.lock);
}

void failConsumer(int64_t session, int64_t ownerGen) {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    if (ownerCurrentLocked(st, session, ownerGen)) {
        if (st.touchForwarded && !st.touchCancelled) {
            sendPalmCancelSequenceLocked(st);
        }
        resetGateStateLocked(st);
        advanceOwnerLocked(st, /*emit=*/true);
        wakeLoopLocked(st);
    }
    pthread_mutex_unlock(&st.lock);
}

std::string getDiagnosticsString() {
    TakeoverState& st = globalState();
    pthread_mutex_lock(&st.lock);
    char buf[512];
    snprintf(buf, sizeof(buf),
             "active=%d grabbed=%d relayReg=%d grabAllowed=%d gates=%d pending=%d dev=%s relay=%s err=%s",
             st.sessionActive ? 1 : 0,
             st.grabbed ? 1 : 0,
             st.relayRegistered ? 1 : 0,
             st.grabAllowed.load() ? 1 : 0,
             st.gateCount,
             st.pendingCount,
             st.physicalPath.c_str(),
             st.relayName.c_str(),
             st.lastError.c_str());
    pthread_mutex_unlock(&st.lock);
    return std::string(buf);
}

}  // namespace xgesture::takeover
