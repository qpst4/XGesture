#include "takeover_engine.h"

#include <android/log.h>
#include <algorithm>
#include <cstdio>
#include <cstring>

#define LOG_TAG "XGestureGate"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

namespace xgesture::takeover {

namespace {

inline int64_t eventTimeMs(const struct input_event& ev, int64_t fallbackMs) {
    if (ev.time.tv_sec == 0 && ev.time.tv_usec == 0) {
        return fallbackMs;
    }
    return static_cast<int64_t>(ev.time.tv_sec) * 1000LL + static_cast<int64_t>(ev.time.tv_usec) / 1000LL;
}

bool enqueueFrameLocked(TakeoverState& st, int64_t nowMs) {
    if (st.pendingCount + st.frameBufCount > kMaxPendingEvents) {
        LOGW("pending queue overflow (%d + %d > %d)", st.pendingCount, st.frameBufCount, kMaxPendingEvents);
        return false;
    }
    for (int i = 0; i < st.frameBufCount; ++i) {
        st.pending[st.pendingCount].ev = st.frameBuf[i];
        st.pending[st.pendingCount].enqueuedAtMs = nowMs;
        st.pendingCount++;
    }
    return true;
}

bool flushPendingToUinputLocked(TakeoverState& st) {
    if (st.pendingCount <= 0) return true;
    if (st.uinputFd < 0) {
        st.pendingCount = 0;
        return false;
    }
    struct input_event batch[32];
    int offset = 0;
    while (offset < st.pendingCount) {
        int chunk = std::min(32, st.pendingCount - offset);
        for (int i = 0; i < chunk; ++i) {
            batch[i] = st.pending[offset + i].ev;
        }
        if (!writeEventsToUinput(st.uinputFd, batch, static_cast<size_t>(chunk))) {
            st.fatalError = true;
            st.lastError = "pending flush uinput write failed";
            st.pendingCount = 0;
            return false;
        }
        offset += chunk;
    }
    st.pendingCount = 0;
    st.touchForwarded = true;
    return true;
}

const NativeGate* findDirectCaptureGateLocked(const TakeoverState& st, int32_t rotX, int32_t rotY, int pointerCount) {
    for (int i = 0; i < st.gateCount; ++i) {
        const NativeGate& g = st.gates[i];
        if ((g.flags & kGateFlagDirectCapture) == 0) continue;
        if (g.pointerCount != pointerCount) continue;
        if (rotX >= g.left && rotX <= g.right && rotY >= g.top && rotY <= g.bottom) {
            return &g;
        }
    }
    return nullptr;
}

void maybeEmitCheckpointLocked(TakeoverState& st, int64_t nowMs) {
    if (st.outFd < 0 || !st.gateActive) return;
    if (st.checkpointPending) {
        if (nowMs - st.checkpointSentAtMs >= kAckStallTimeoutMs) {
            LOGW("consumer ack stalled for %lld ms, failing open",
                 static_cast<long long>(nowMs - st.checkpointSentAtMs));
            char line[96];
            snprintf(line, sizeof(line), "xg-cancel:%lld:%lld:%u:%lld:%lld\n",
                     static_cast<long long>(st.sessionId),
                     static_cast<long long>(st.ownerGeneration.load()),
                     static_cast<unsigned>(st.gateTargetId),
                     static_cast<long long>(nowMs),
                     static_cast<long long>(st.gateDownTimeMs));
            writeControlLineLocked(st, line);
            releaseGateLocked(st, /*allowReplay=*/false);
            st.checkpointPending = false;
            advanceOwnerLocked(st, /*emit=*/true);
        }
        return;
    }
    if (nowMs - st.checkpointSentAtMs >= kAckIntervalMs) {
        st.checkpointSeq++;
        st.checkpointPending = true;
        st.checkpointSentAtMs = nowMs;
        char line[64];
        snprintf(line, sizeof(line), "xg-check:%lld\n", static_cast<long long>(st.checkpointSeq));
        writeControlLineLocked(st, line);
    }
}

}  // namespace

void rotatePanelCoord(const TakeoverState& st, int32_t rawX, int32_t rawY, int32_t& outRotX, int32_t& outRotY) {
    const int32_t dx = rawX - st.cfgPanelMinX;
    const int32_t dy = rawY - st.cfgPanelMinY;
    switch (st.rotation & 3) {
        case 1:
            outRotX = dy;
            outRotY = st.cfgPanelRangeX - dx;
            break;
        case 2:
            outRotX = st.cfgPanelRangeX - dx;
            outRotY = st.cfgPanelRangeY - dy;
            break;
        case 3:
            outRotX = st.cfgPanelRangeY - dy;
            outRotY = dx;
            break;
        case 0:
        default:
            outRotX = dx;
            outRotY = dy;
            break;
    }
}

void rotPanelToScreen(const TakeoverState& st, int32_t rotX, int32_t rotY, float& outScreenX, float& outScreenY) {
    const int32_t rotW = (st.rotation & 1) ? st.cfgPanelRangeY : st.cfgPanelRangeX;
    const int32_t rotH = (st.rotation & 1) ? st.cfgPanelRangeX : st.cfgPanelRangeY;
    const float safeRotW = rotW > 0 ? static_cast<float>(rotW) : 1.0f;
    const float safeRotH = rotH > 0 ? static_cast<float>(rotH) : 1.0f;
    outScreenX = static_cast<float>(rotX) * static_cast<float>(st.screenW) / safeRotW;
    outScreenY = static_cast<float>(rotY) * static_cast<float>(st.screenH) / safeRotH;
}

bool ownerCurrentLocked(const TakeoverState& st, int64_t session, int64_t ownerGen) {
    return st.sessionActive &&
           !st.fatalError &&
           session != 0 &&
           session == st.sessionId &&
           ownerGen > 0 &&
           ownerGen == st.ownerGeneration.load();
}

void resetGateStateLocked(TakeoverState& st) {
    st.gateActive = false;
    st.gateDirectCapture = false;
    st.gateMatched = false;
    st.gateCommitted = false;
    st.touchForwarded = false;
    st.touchCancelled = false;
    st.gateTargetId = 0;
    st.gatePrimarySlot = -1;
    st.gateLockedPointerCount = 0;
    st.gateAllowedFlags = 0;
    st.gateMatchedFlags = 0;
    st.gateDownTimeMs = 0;
    st.gateStartedAtMs = 0;
    st.pendingCount = 0;
    st.checkpointPending = false;
}

bool releaseGateLocked(TakeoverState& st, bool allowReplay) {
    if (!st.gateActive) return true;
    bool ok = true;
    if (!st.touchCancelled && allowReplay && st.pendingCount > 0) {
        const int64_t nowMs = nowMonotonicMs();
        const int64_t oldestAge = nowMs - st.pending[0].enqueuedAtMs;
        if (st.touchForwarded || oldestAge < kStaleQueueReplayMs) {
            ok = flushPendingToUinputLocked(st);
        }
    }
    resetGateStateLocked(st);
    st.inputPipelineClean = (st.activeSlotCount == 0 && !st.frameHasEvents);
    return ok;
}

static void emitDirectCaptureCancelLocked(TakeoverState& st, int64_t nowMs) {
    if (!st.gateActive || !st.gateDirectCapture) return;
    char line[128];
    snprintf(line, sizeof(line), "xg-cancel:%lld:%lld:%u:%lld:%lld\n",
             static_cast<long long>(st.sessionId),
             static_cast<long long>(st.ownerGeneration.load()),
             static_cast<unsigned>(st.gateTargetId),
             static_cast<long long>(nowMs),
             static_cast<long long>(st.gateDownTimeMs));
    writeControlLineLocked(st, line);
}

bool configureGatesLocked(
    TakeoverState& st,
    int64_t session,
    int64_t configGen,
    const int32_t* rows,
    int rowCount,
    int32_t panelMinX,
    int32_t panelMinY,
    int32_t panelRangeX,
    int32_t panelRangeY,
    int32_t screenW,
    int32_t screenH,
    int32_t rotation,
    int32_t edgeX,
    int32_t edgeY) {
    if (!st.sessionActive || st.fatalError || session == 0 || session != st.sessionId) {
        return false;
    }
    if (configGen <= st.lastConfigGeneration) {
        return false;
    }
    if (rowCount < 0 || rowCount > kMaxGates || (rowCount > 0 && rows == nullptr)) {
        return false;
    }
    if (panelMinX < 0 || panelMinY < 0 || panelRangeX < 1 || panelRangeY < 1) {
        return false;
    }
    if (screenW < 1 || screenH < 1 || rotation < 0 || rotation > 3 || edgeX < 1 || edgeY < 1) {
        return false;
    }

    const int32_t rotW = (rotation & 1) ? panelRangeY : panelRangeX;
    const int32_t rotH = (rotation & 1) ? panelRangeX : panelRangeY;

    NativeGate parsed[kMaxGates];
    for (int i = 0; i < rowCount; ++i) {
        const int32_t left = rows[i * 6 + 0];
        const int32_t top = rows[i * 6 + 1];
        const int32_t right = rows[i * 6 + 2];
        const int32_t bottom = rows[i * 6 + 3];
        const uint32_t rawFlags = static_cast<uint32_t>(rows[i * 6 + 4]);
        const int32_t pointerCount = rows[i * 6 + 5];

        if (left < 0 || top < 0 || left > right || top > bottom || right > rotW || bottom > rotH) {
            return false;
        }
        if (pointerCount < 1 || pointerCount > kMaxSlots) {
            return false;
        }
        const uint32_t gestureFlags = rawFlags & ~kGateTargetMask;
        if (gestureFlags == 0) {
            return false;
        }
        parsed[i].left = left;
        parsed[i].top = top;
        parsed[i].right = right;
        parsed[i].bottom = bottom;
        parsed[i].flags = gestureFlags;
        parsed[i].targetId = static_cast<uint8_t>((rawFlags & kGateTargetMask) >> kGateTargetShift);
        parsed[i].pointerCount = pointerCount;
    }

    // 仅打断非直触门控；正在进行的直触手势（悬浮球/触钮/Dock/角轮盘）只更新矩形表供下次按下生效，
    // 避免键盘弹出/重排触发配置刷新时静默清掉 gateActive 导致松手（ACTION_UP）丢失与画面滞留。
    if (st.gateActive && !st.gateDirectCapture) {
        releaseGateLocked(st, /*allowReplay=*/true);
    }

    for (int i = 0; i < rowCount; ++i) {
        st.gates[i] = parsed[i];
    }
    st.gateCount = rowCount;
    st.lastConfigGeneration = configGen;
    st.cfgPanelMinX = panelMinX;
    st.cfgPanelMinY = panelMinY;
    st.cfgPanelRangeX = panelRangeX;
    st.cfgPanelRangeY = panelRangeY;
    st.screenW = screenW;
    st.screenH = screenH;
    st.rotation = rotation;
    st.edgeX = edgeX;
    st.edgeY = edgeY;

    LOGI("Configured %d touch gates (gen=%lld, rot=%d, screen=%dx%d, panel=%d,%d+%dx%d)",
         rowCount, static_cast<long long>(configGen), rotation, screenW, screenH,
         panelMinX, panelMinY, panelRangeX, panelRangeY);
    return true;
}

bool commitGateLocked(TakeoverState& st, int64_t session, int64_t ownerGen, uint32_t flag) {
    if (!ownerCurrentLocked(st, session, ownerGen)) return false;
    if (flag == 0 || (flag & (flag - 1u)) != 0) return false;
    if (st.uinputFd < 0 || !st.grabbed || st.resyncing || !st.grabAllowed.load()) return false;
    if (!st.gateActive) return false;
    if ((st.gateAllowedFlags & flag) == 0) return false;

    if (st.touchForwarded && !st.touchCancelled) {
        if (!sendPalmCancelSequenceLocked(st)) {
            return false;
        }
    }
    st.gateCommitted = true;
    st.pendingCount = 0;
    st.inputPipelineClean = (st.activeSlotCount == 0 && !st.frameHasEvents);
    return true;
}

bool releaseGateExternalLocked(TakeoverState& st, int64_t session, int64_t ownerGen, int32_t expectedPointers) {
    if (!ownerCurrentLocked(st, session, ownerGen)) return false;
    if (!st.gateActive || st.uinputFd < 0 || !st.grabbed) return true;
    if (expectedPointers >= 1 && st.gateLockedPointerCount != expectedPointers) {
        // Stale release: ignore without clearing active gate, return true (GMD spec §2.8)
        return true;
    }
    return releaseGateLocked(st, /*allowReplay=*/true);
}

int32_t getGateStatusLocked(TakeoverState& st, int64_t session, int64_t ownerGen) {
    if (!ownerCurrentLocked(st, session, ownerGen) || !st.gateActive) {
        return -1;
    }
    if (!st.gateMatched || st.gateMatchedFlags == 0) {
        return 0;
    }
    return static_cast<int32_t>(
        (st.gateMatchedFlags & ~kGateTargetMask) |
        (static_cast<uint32_t>(st.gateTargetId) << kGateTargetShift));
}

bool setForwardingLocked(TakeoverState& st, int64_t session, int64_t ownerGen, bool forward) {
    if (!ownerCurrentLocked(st, session, ownerGen)) return false;
    if (st.uinputFd < 0 || !st.grabbed || st.resyncing || !st.grabAllowed.load()) return false;
    if (forward) {
        if (st.gateActive) {
            releaseGateLocked(st, /*allowReplay=*/true);
        }
        st.forwardingEnabled = true;
        wakeLoopLocked(st);
        return true;
    } else {
        st.forwardingEnabled = false;
        if (st.touchForwarded && !st.touchCancelled) {
            sendPalmCancelSequenceLocked(st);
        }
        emitDirectCaptureCancelLocked(st, nowMonotonicMs());
        resetGateStateLocked(st);
        return true;
    }
}

int32_t prepareInputCancellationLocked(TakeoverState& st, int64_t session, int64_t ownerGen) {
    if (!ownerCurrentLocked(st, session, ownerGen)) return 0;
    if (st.uinputFd < 0 || !st.grabbed || st.resyncing || !st.grabAllowed.load()) return 0;

    int32_t result = 2;
    if (st.gateActive) {
        if (st.touchForwarded && !st.touchCancelled) {
            result = 1;
        } else {
            result = 2;
        }
        emitDirectCaptureCancelLocked(st, nowMonotonicMs());
        resetGateStateLocked(st);
    } else {
        if (st.activeSlotCount > 0 && st.inputPipelineClean) {
            st.inputPipelineClean = false;
            result = 1;
        } else {
            result = 2;
        }
    }
    return result;
}

bool cancelForwardedTouchLocked(TakeoverState& st, int64_t session, int64_t ownerGen) {
    if (!ownerCurrentLocked(st, session, ownerGen)) return false;
    if (st.uinputFd < 0 || !st.grabbed || st.resyncing || !st.grabAllowed.load()) return false;
    return sendPalmCancelSequenceLocked(st);
}

void handlePhysicalEventLocked(TakeoverState& st, const struct input_event& ev, int64_t nowMs) {
    if (st.fatalError) return;

    // Handle SYN_DROPPED immediately
    if (ev.type == EV_SYN && ev.code == SYN_DROPPED) {
        st.resyncing = true;
        st.frameBufCount = 0;
        st.activeSlotMask = 0;
        st.activeSlotCount = 0;
        for (int i = 0; i < kMaxSlots; ++i) {
            st.slots[i] = SlotState{};
        }
        if (st.touchForwarded && !st.touchCancelled) {
            sendPalmCancelSequenceLocked(st);
        }
        resetGateStateLocked(st);
        advanceOwnerLocked(st, /*emit=*/true);
        writeControlLineLocked(st, "xg-drop\n");
        if (st.uinputFd >= 0 && st.grabbed) {
            writeEventsToUinput(st.uinputFd, &ev, 1);
        }
        return;
    }

    if (st.resyncing) {
        if (ev.type == EV_SYN && ev.code == SYN_REPORT) {
            st.resyncing = false;
        }
        if (st.uinputFd >= 0 && st.grabbed) {
            writeEventsToUinput(st.uinputFd, &ev, 1);
        }
        return;
    }

    // Track slot & key state
    if (ev.type == EV_ABS) {
        if (ev.code == ABS_MT_SLOT) {
            if (ev.value >= 0 && ev.value < kMaxSlots) {
                st.currentSlot = ev.value;
            }
        } else if (st.currentSlot >= 0 && st.currentSlot < kMaxSlots) {
            SlotState& slot = st.slots[st.currentSlot];
            if (ev.code == ABS_MT_TRACKING_ID) {
                if (ev.value >= 0) {
                    const bool wasIdle = (st.activeSlotCount == 0);
                    if (!slot.active) {
                        slot.active = true;
                        st.activeSlotMask |= (1ULL << st.currentSlot);
                        st.activeSlotCount++;
                    }
                    slot.trackingId = ev.value;
                    if (wasIdle) {
                        advanceOwnerLocked(st, /*emit=*/false);
                    }
                } else {
                    if (slot.active) {
                        slot.active = false;
                        slot.hasX = false;
                        slot.hasY = false;
                        slot.trackingId = -1;
                        st.activeSlotMask &= ~(1ULL << st.currentSlot);
                        if (st.activeSlotCount > 0) st.activeSlotCount--;
                    }
                }
            } else if (ev.code == ABS_MT_POSITION_X) {
                slot.rawX = ev.value;
                slot.hasX = true;
            } else if (ev.code == ABS_MT_POSITION_Y) {
                slot.rawY = ev.value;
                slot.hasY = true;
            }
        }
    } else if (ev.type == EV_KEY && ev.code <= KEY_MAX) {
        if (ev.value != 0) {
            st.keyState[ev.code / 8] |= static_cast<uint8_t>(1u << (ev.code % 8));
        } else {
            st.keyState[ev.code / 8] &= static_cast<uint8_t>(~(1u << (ev.code % 8)));
        }
    }

    // Buffer current frame until SYN_REPORT
    if (st.frameBufCount < static_cast<int>(sizeof(st.frameBuf) / sizeof(st.frameBuf[0]))) {
        st.frameBuf[st.frameBufCount++] = ev;
    }
    st.frameHasEvents = true;

    if (ev.type != EV_SYN || ev.code != SYN_REPORT) {
        return;
    }

    // --- SYN_REPORT frame settlement ---
    const int64_t evMs = eventTimeMs(ev, nowMs);
    const bool relayActive = st.relayRequired && st.grabbed && st.uinputFd >= 0;

    if (!relayActive) {
        st.frameBufCount = 0;
        st.frameHasEvents = false;
        st.prevActiveSlotMask = st.activeSlotMask;
        return;
    }

    if (!st.forwardingEnabled) {
        st.frameBufCount = 0;
        st.frameHasEvents = false;
        st.prevActiveSlotMask = st.activeSlotMask;
        return;
    }

    const bool justStartedContact = (st.prevActiveSlotMask == 0 && st.activeSlotMask != 0);

    // Check if a fresh contact hits a direct-capture trigger handle gate
    if (!st.gateActive && justStartedContact && st.activeSlotCount == 1 && st.gateCount > 0) {
        int primarySlot = -1;
        for (int s = 0; s < kMaxSlots; ++s) {
            if (st.slots[s].active && st.slots[s].hasX && st.slots[s].hasY) {
                primarySlot = s;
                break;
            }
        }
        if (primarySlot >= 0) {
            int32_t rotX = 0, rotY = 0;
            rotatePanelCoord(st, st.slots[primarySlot].rawX, st.slots[primarySlot].rawY, rotX, rotY);
            const NativeGate* hit = findDirectCaptureGateLocked(st, rotX, rotY, 1);
            if (hit != nullptr) {
                st.gateActive = true;
                st.gateDirectCapture = true;
                st.gateMatched = true;
                st.gateCommitted = false;
                st.touchForwarded = false;
                st.touchCancelled = false;
                st.gateTargetId = hit->targetId;
                st.gatePrimarySlot = primarySlot;
                st.gateLockedPointerCount = 1;
                st.gateAllowedFlags = hit->flags;
                st.gateMatchedFlags = kGateFlagDirectCapture;
                st.gateDownTimeMs = evMs;
                st.gateStartedAtMs = nowMs;
                st.checkpointSentAtMs = nowMs;
                st.checkpointPending = false;

                if (!enqueueFrameLocked(st, nowMs)) {
                    resetGateStateLocked(st);
                    advanceOwnerLocked(st, /*emit=*/true);
                    writeControlLineLocked(st, "xg-drop\n");
                } else {
                    float sx = 0.0f, sy = 0.0f;
                    rotPanelToScreen(st, rotX, rotY, sx, sy);
                    st.gateLastScreenX = static_cast<int32_t>(sx);
                    st.gateLastScreenY = static_cast<int32_t>(sy);
                    emitOwnerLocked(st);
                    char line[160];
                    snprintf(line, sizeof(line), "xg-down:%lld:%lld:%u:%.2f:%.2f:%lld:%lld\n",
                             static_cast<long long>(st.sessionId),
                             static_cast<long long>(st.ownerGeneration.load()),
                             static_cast<unsigned>(st.gateTargetId),
                             sx, sy,
                             static_cast<long long>(evMs),
                             static_cast<long long>(st.gateDownTimeMs));
                    writeControlLineLocked(st, line);
                }
                st.frameBufCount = 0;
                st.frameHasEvents = false;
                st.prevActiveSlotMask = st.activeSlotMask;
                return;
            }
        }
    }

    // Active direct-capture gate: hold events & stream screen coordinates to App
    if (st.gateActive && st.gateDirectCapture) {
        if (!st.gateCommitted) {
            if (!enqueueFrameLocked(st, nowMs)) {
                char line[128];
                snprintf(line, sizeof(line), "xg-cancel:%lld:%lld:%u:%lld:%lld\n",
                         static_cast<long long>(st.sessionId),
                         static_cast<long long>(st.ownerGeneration.load()),
                         static_cast<unsigned>(st.gateTargetId),
                         static_cast<long long>(evMs),
                         static_cast<long long>(st.gateDownTimeMs));
                writeControlLineLocked(st, line);
                resetGateStateLocked(st);
                advanceOwnerLocked(st, /*emit=*/true);
                writeControlLineLocked(st, "xg-drop\n");
                st.frameBufCount = 0;
                st.frameHasEvents = false;
                st.prevActiveSlotMask = st.activeSlotMask;
                return;
            }
        }

        const int pSlot = st.gatePrimarySlot;
        float sx = static_cast<float>(st.gateLastScreenX);
        float sy = static_cast<float>(st.gateLastScreenY);
        if (pSlot >= 0 && pSlot < kMaxSlots && st.slots[pSlot].hasX && st.slots[pSlot].hasY) {
            int32_t rotX = 0, rotY = 0;
            rotatePanelCoord(st, st.slots[pSlot].rawX, st.slots[pSlot].rawY, rotX, rotY);
            rotPanelToScreen(st, rotX, rotY, sx, sy);
            st.gateLastScreenX = static_cast<int32_t>(sx);
            st.gateLastScreenY = static_cast<int32_t>(sy);
        }

        if (st.activeSlotCount == 0 || (pSlot >= 0 && !st.slots[pSlot].active)) {
            char line[160];
            snprintf(line, sizeof(line), "xg-up:%lld:%lld:%u:%.2f:%.2f:%lld:%lld\n",
                     static_cast<long long>(st.sessionId),
                     static_cast<long long>(st.ownerGeneration.load()),
                     static_cast<unsigned>(st.gateTargetId),
                     sx, sy,
                     static_cast<long long>(evMs),
                     static_cast<long long>(st.gateDownTimeMs));
            writeControlLineLocked(st, line);
            // Contact finished while gated: discard held events and reset gate
            resetGateStateLocked(st);
            st.inputPipelineClean = (st.activeSlotCount == 0);
        } else {
            char line[160];
            snprintf(line, sizeof(line), "xg-move:%lld:%lld:%u:%.2f:%.2f:%lld:%lld\n",
                     static_cast<long long>(st.sessionId),
                     static_cast<long long>(st.ownerGeneration.load()),
                     static_cast<unsigned>(st.gateTargetId),
                     sx, sy,
                     static_cast<long long>(evMs),
                     static_cast<long long>(st.gateDownTimeMs));
            writeControlLineLocked(st, line);
            maybeEmitCheckpointLocked(st, nowMs);
        }

        st.frameBufCount = 0;
        st.frameHasEvents = false;
        st.prevActiveSlotMask = st.activeSlotMask;
        return;
    }

    // Normal passthrough: write raw 24-byte events directly to uinput
    if (st.frameBufCount > 0) {
        if (!writeEventsToUinput(st.uinputFd, st.frameBuf, static_cast<size_t>(st.frameBufCount))) {
            st.fatalError = true;
            st.lastError = "passthrough uinput write failed";
        }
    }
    st.frameBufCount = 0;
    st.frameHasEvents = false;
    st.prevActiveSlotMask = st.activeSlotMask;
    st.inputPipelineClean = (st.activeSlotCount == 0);
}

void checkTimeoutsLocked(TakeoverState& st, int64_t nowMs) {
    if (!st.gateActive) return;

    // 1. Ack stall watchdog (500ms)
    if (st.checkpointPending && (nowMs - st.checkpointSentAtMs >= kAckStallTimeoutMs)) {
        LOGW("timeout: consumer ack stalled, releasing gate");
        char line[128];
        snprintf(line, sizeof(line), "xg-cancel:%lld:%lld:%u:%lld:%lld\n",
                 static_cast<long long>(st.sessionId),
                 static_cast<long long>(st.ownerGeneration.load()),
                 static_cast<unsigned>(st.gateTargetId),
                 static_cast<long long>(nowMs),
                 static_cast<long long>(st.gateDownTimeMs));
        writeControlLineLocked(st, line);
        releaseGateLocked(st, /*allowReplay=*/false);
        advanceOwnerLocked(st, /*emit=*/true);
        return;
    }

    // 2. Uncommitted direct-capture gate watchdog (450ms): App failed to commit or release
    if (st.gateDirectCapture && !st.gateCommitted &&
        (nowMs - st.gateStartedAtMs >= kUncommittedDirectTimeoutMs)) {
        LOGW("timeout: direct-capture gate uncommitted for %lld ms, failing open",
             static_cast<long long>(nowMs - st.gateStartedAtMs));
        char line[128];
        snprintf(line, sizeof(line), "xg-cancel:%lld:%lld:%u:%lld:%lld\n",
                 static_cast<long long>(st.sessionId),
                 static_cast<long long>(st.ownerGeneration.load()),
                 static_cast<unsigned>(st.gateTargetId),
                 static_cast<long long>(nowMs),
                 static_cast<long long>(st.gateDownTimeMs));
        writeControlLineLocked(st, line);
        releaseGateLocked(st, /*allowReplay=*/true);
        advanceOwnerLocked(st, /*emit=*/true);
    }
}

}  // namespace xgesture::takeover
