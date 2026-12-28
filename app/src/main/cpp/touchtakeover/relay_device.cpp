#include "takeover_engine.h"

#include <android/log.h>
#include <cerrno>
#include <cstdio>
#include <cstring>
#include <fcntl.h>
#include <linux/uinput.h>
#include <sys/ioctl.h>
#include <unistd.h>

#define LOG_TAG "XGestureRelay"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace xgesture::takeover {

namespace {

inline bool testBit(const uint8_t* bits, int bit) {
    return (bits[bit / 8] & (1u << (bit % 8))) != 0;
}

template <typename T>
void mirrorBits(int physFd, int uinputFd, int evType, unsigned long uiIoctl, int maxCode) {
    const size_t byteLen = static_cast<size_t>((maxCode + 7) / 8 + 1);
    std::vector<uint8_t> bits(byteLen, 0);
    if (ioctl(physFd, EVIOCGBIT(evType, byteLen), bits.data()) < 0) {
        return;
    }
    ioctl(uinputFd, UI_SET_EVBIT, evType);
    for (int code = 0; code <= maxCode; ++code) {
        if (testBit(bits.data(), code)) {
            ioctl(uinputFd, uiIoctl, code);
        }
    }
}

}  // namespace

bool inspectTouchDevice(int fd, PanelInfo& outPanel) {
    outPanel = PanelInfo{};
    uint8_t evBits[(EV_MAX + 7) / 8 + 1] = {0};
    if (ioctl(fd, EVIOCGBIT(0, sizeof(evBits)), evBits) < 0) {
        return false;
    }
    if (!testBit(evBits, EV_ABS)) {
        return false;
    }

    uint8_t absBits[(ABS_MAX + 7) / 8 + 1] = {0};
    if (ioctl(fd, EVIOCGBIT(EV_ABS, sizeof(absBits)), absBits) < 0) {
        return false;
    }
    if (!testBit(absBits, ABS_MT_SLOT) ||
        !testBit(absBits, ABS_MT_TRACKING_ID) ||
        !testBit(absBits, ABS_MT_POSITION_X) ||
        !testBit(absBits, ABS_MT_POSITION_Y)) {
        return false;
    }

    struct input_absinfo slotInfo{};
    struct input_absinfo xInfo{};
    struct input_absinfo yInfo{};
    struct input_absinfo trackInfo{};
    if (ioctl(fd, EVIOCGABS(ABS_MT_SLOT), &slotInfo) < 0 ||
        ioctl(fd, EVIOCGABS(ABS_MT_POSITION_X), &xInfo) < 0 ||
        ioctl(fd, EVIOCGABS(ABS_MT_POSITION_Y), &yInfo) < 0 ||
        ioctl(fd, EVIOCGABS(ABS_MT_TRACKING_ID), &trackInfo) < 0) {
        return false;
    }

    if (slotInfo.minimum != 0 || slotInfo.maximum < 0 || slotInfo.maximum >= kMaxSlots) {
        return false;
    }
    if (xInfo.minimum >= xInfo.maximum || yInfo.minimum >= yInfo.maximum) {
        return false;
    }

    outPanel.minX = xInfo.minimum;
    outPanel.maxX = xInfo.maximum;
    outPanel.minY = yInfo.minimum;
    outPanel.maxY = yInfo.maximum;
    outPanel.maxSlot = slotInfo.maximum;
    outPanel.valid = true;
    return true;
}

bool writeEventsToUinput(int uinputFd, const struct input_event* events, size_t count) {
    if (uinputFd < 0 || count == 0) return true;
    const size_t totalBytes = count * sizeof(struct input_event);
    const uint8_t* ptr = reinterpret_cast<const uint8_t*>(events);
    size_t written = 0;
    while (written < totalBytes) {
        ssize_t n = write(uinputFd, ptr + written, totalBytes - written);
        if (n < 0) {
            if (errno == EINTR) continue;
            LOGE("uinput write failed: errno=%d (%s)", errno, strerror(errno));
            return false;
        }
        if (n == 0) {
            LOGE("uinput write returned 0");
            return false;
        }
        written += static_cast<size_t>(n);
    }
    return true;
}

void syncInitialRelaySlots(int uinputFd, int maxSlot) {
    if (uinputFd < 0) return;
    std::vector<struct input_event> initEvents;
    initEvents.reserve(static_cast<size_t>(maxSlot + 1) * 2 + 4);
    auto pushEv = [&](uint16_t type, uint16_t code, int32_t value) {
        struct input_event ev{};
        ev.type = type;
        ev.code = code;
        ev.value = value;
        initEvents.push_back(ev);
    };
    for (int s = 0; s <= maxSlot && s < kMaxSlots; ++s) {
        pushEv(EV_ABS, ABS_MT_SLOT, s);
        pushEv(EV_ABS, ABS_MT_TRACKING_ID, -1);
    }
    pushEv(EV_ABS, ABS_MT_SLOT, 0);
    pushEv(EV_KEY, BTN_TOUCH, 0);
    pushEv(EV_SYN, SYN_REPORT, 0);
    writeEventsToUinput(uinputFd, initEvents.data(), initEvents.size());
}

bool createRelayDevice(int physicalFd, int64_t sessionId, RelayDeviceInfo& outInfo, std::string& outErr) {
    outInfo = RelayDeviceInfo{};
    if (!inspectTouchDevice(physicalFd, outInfo.panel)) {
        outErr = "physical device is not a supported Protocol B touchscreen";
        return false;
    }

    int ufd = open("/dev/uinput", O_WRONLY | O_NONBLOCK | O_CLOEXEC);
    if (ufd < 0) {
        char buf[128];
        snprintf(buf, sizeof(buf), "open /dev/uinput failed: errno=%d (%s)", errno, strerror(errno));
        outErr = buf;
        return false;
    }

    uint8_t evBits[(EV_MAX + 7) / 8 + 1] = {0};
    if (ioctl(physicalFd, EVIOCGBIT(0, sizeof(evBits)), evBits) < 0) {
        outErr = "EVIOCGBIT(0) failed";
        close(ufd);
        return false;
    }

    if (testBit(evBits, EV_KEY)) mirrorBits<int>(physicalFd, ufd, EV_KEY, UI_SET_KEYBIT, KEY_MAX);
    if (testBit(evBits, EV_REL)) mirrorBits<int>(physicalFd, ufd, EV_REL, UI_SET_RELBIT, REL_MAX);
    if (testBit(evBits, EV_MSC)) mirrorBits<int>(physicalFd, ufd, EV_MSC, UI_SET_MSCBIT, MSC_MAX);
    if (testBit(evBits, EV_SW))  mirrorBits<int>(physicalFd, ufd, EV_SW,  UI_SET_SWBIT,  SW_MAX);
    if (testBit(evBits, EV_LED)) mirrorBits<int>(physicalFd, ufd, EV_LED, UI_SET_LEDBIT, LED_MAX);
    if (testBit(evBits, EV_SND)) mirrorBits<int>(physicalFd, ufd, EV_SND, UI_SET_SNDBIT, SND_MAX);

    // Mirror EV_ABS with exact absinfo ranges
    uint8_t absBits[(ABS_MAX + 7) / 8 + 1] = {0};
    if (ioctl(physicalFd, EVIOCGBIT(EV_ABS, sizeof(absBits)), absBits) < 0) {
        outErr = "EVIOCGBIT(EV_ABS) failed";
        close(ufd);
        return false;
    }
    ioctl(ufd, UI_SET_EVBIT, EV_ABS);

    bool hadToolType = false;
    struct input_absinfo toolTypeInfo{};
    for (int code = 0; code <= ABS_MAX; ++code) {
        if (!testBit(absBits, code)) continue;
        struct input_absinfo info{};
        if (ioctl(physicalFd, EVIOCGABS(code), &info) < 0) continue;
        if (code == ABS_MT_TOOL_TYPE) {
            hadToolType = true;
            toolTypeInfo = info;
            continue;  // configured right below with guaranteed max >= 2
        }
        ioctl(ufd, UI_SET_ABSBIT, code);
        struct uinput_abs_setup absSetup{};
        absSetup.code = static_cast<uint16_t>(code);
        absSetup.absinfo = info;
        if (code == ABS_MT_TRACKING_ID) {
            absSetup.absinfo.value = -1;
        } else if (absSetup.absinfo.value < 0 && absSetup.absinfo.minimum >= 0) {
            absSetup.absinfo.value = absSetup.absinfo.minimum;
        }
        ioctl(ufd, UI_ABS_SETUP, &absSetup);
    }

    // Force ABS_MT_TOOL_TYPE (0..2) so PALM cancellation is always available
    ioctl(ufd, UI_SET_ABSBIT, ABS_MT_TOOL_TYPE);
    struct uinput_abs_setup toolSetup{};
    toolSetup.code = ABS_MT_TOOL_TYPE;
    if (hadToolType) {
        toolSetup.absinfo = toolTypeInfo;
    }
    toolSetup.absinfo.value = 0;
    toolSetup.absinfo.minimum = 0;
    if (toolSetup.absinfo.maximum < 2) {
        toolSetup.absinfo.maximum = 2;
    }
    bool toolOk = (ioctl(ufd, UI_ABS_SETUP, &toolSetup) == 0);

    // Mirror input properties (e.g. INPUT_PROP_DIRECT)
    uint8_t propBits[(INPUT_PROP_MAX + 7) / 8 + 1] = {0};
    if (ioctl(physicalFd, EVIOCGPROP(sizeof(propBits)), propBits) >= 0) {
        for (int prop = 0; prop <= INPUT_PROP_MAX; ++prop) {
            if (testBit(propBits, prop)) {
                ioctl(ufd, UI_SET_PROPBIT, prop);
            }
        }
    }

    struct uinput_setup setup{};
    struct input_id physId{};
    if (ioctl(physicalFd, EVIOCGID, &physId) == 0) {
        setup.id = physId;
    } else {
        setup.id.bustype = BUS_VIRTUAL;
    }

    char physName[80] = {0};
    if (ioctl(physicalFd, EVIOCGNAME(sizeof(physName) - 1), physName) < 0 || physName[0] == '\0') {
        snprintf(physName, sizeof(physName), "XGesture Touchscreen");
    }
    snprintf(
        setup.name,
        sizeof(setup.name),
        "XGesture Relay %llx %.48s",
        static_cast<unsigned long long>(sessionId),
        physName);

    if (ioctl(ufd, UI_DEV_SETUP, &setup) < 0) {
        char buf[128];
        snprintf(buf, sizeof(buf), "UI_DEV_SETUP failed: errno=%d (%s)", errno, strerror(errno));
        outErr = buf;
        close(ufd);
        return false;
    }
    if (ioctl(ufd, UI_DEV_CREATE) < 0) {
        char buf[128];
        snprintf(buf, sizeof(buf), "UI_DEV_CREATE failed: errno=%d (%s)", errno, strerror(errno));
        outErr = buf;
        close(ufd);
        return false;
    }

    syncInitialRelaySlots(ufd, outInfo.panel.maxSlot);

    outInfo.uinputFd = ufd;
    outInfo.hasToolType = toolOk;
    outInfo.relayName = setup.name;
    LOGI("Created uinput relay '%s' range=(%d..%d, %d..%d) slots=0..%d toolType=%d",
         outInfo.relayName.c_str(),
         outInfo.panel.minX, outInfo.panel.maxX,
         outInfo.panel.minY, outInfo.panel.maxY,
         outInfo.panel.maxSlot,
         toolOk ? 1 : 0);
    return true;
}

void destroyRelayDevice(int& uinputFd) {
    if (uinputFd >= 0) {
        ioctl(uinputFd, UI_DEV_DESTROY);
        close(uinputFd);
        uinputFd = -1;
    }
}

bool sendPalmCancelSequenceLocked(TakeoverState& st) {
    if (st.uinputFd < 0 || !st.hasToolType) {
        return false;
    }
    const uint64_t mask = st.activeSlotMask | st.prevActiveSlotMask;
    std::vector<struct input_event> seq;
    seq.reserve(64);
    auto pushEv = [&](uint16_t type, uint16_t code, int32_t value) {
        struct input_event ev{};
        ev.type = type;
        ev.code = code;
        ev.value = value;
        seq.push_back(ev);
    };

    if (mask != 0) {
        for (int s = 0; s < kMaxSlots; ++s) {
            if (mask & (1ULL << s)) {
                pushEv(EV_ABS, ABS_MT_SLOT, s);
                pushEv(EV_ABS, ABS_MT_TOOL_TYPE, MT_TOOL_PALM);
            }
        }
        pushEv(EV_SYN, SYN_REPORT, 0);

        for (int s = 0; s < kMaxSlots; ++s) {
            if (mask & (1ULL << s)) {
                pushEv(EV_ABS, ABS_MT_SLOT, s);
                pushEv(EV_ABS, ABS_MT_TRACKING_ID, -1);
                pushEv(EV_ABS, ABS_MT_TOOL_TYPE, MT_TOOL_FINGER);
            }
        }
    }

    for (int code = 0; code <= KEY_MAX; ++code) {
        if (testBit(st.keyState, code)) {
            pushEv(EV_KEY, static_cast<uint16_t>(code), 0);
            st.keyState[code / 8] &= static_cast<uint8_t>(~(1u << (code % 8)));
        }
    }

    if (!seq.empty()) {
        pushEv(EV_SYN, SYN_REPORT, 0);
        if (!writeEventsToUinput(st.uinputFd, seq.data(), seq.size())) {
            st.fatalError = true;
            st.lastError = "palm cancel uinput write failed";
            return false;
        }
    }
    st.touchCancelled = true;
    st.prevActiveSlotMask = 0;
    return true;
}

}  // namespace xgesture::takeover
