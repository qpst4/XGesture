#pragma once

#include <atomic>
#include <cstdint>
#include <linux/input.h>
#include <pthread.h>
#include <string>
#include <vector>

namespace xgesture::takeover {

static constexpr int kMaxSlots = 64;
static constexpr int kMaxGates = 512;
static constexpr int kMaxPendingEvents = 4096;

// Flags encoded in each 6-int gate row: [left, top, right, bottom, flags, pointerCount]
static constexpr uint32_t kGateFlagDirectCapture = 0x00004000u;
static constexpr uint32_t kGateTargetMask = 0x00FF0000u;
static constexpr int kGateTargetShift = 16;

// Timeouts aligned with GMD 17.4.0 safety boundaries
static constexpr int64_t kStaleQueueReplayMs = 400;
static constexpr int64_t kTapWaitTimeoutMs = 500;
static constexpr int64_t kCandidateTimeoutMs = 1500;
static constexpr int64_t kAckIntervalMs = 100;
static constexpr int64_t kAckStallTimeoutMs = 500;
static constexpr int64_t kUncommittedDirectTimeoutMs = 450;

struct NativeGate {
    int32_t left = 0;
    int32_t top = 0;
    int32_t right = 0;
    int32_t bottom = 0;
    uint32_t flags = 0;
    uint8_t targetId = 0;
    int32_t pointerCount = 1;
};

struct SlotState {
    bool active = false;
    bool hasX = false;
    bool hasY = false;
    int32_t trackingId = -1;
    int32_t rawX = 0;
    int32_t rawY = 0;
};

struct PendingEvent {
    struct input_event ev;
    int64_t enqueuedAtMs;
};

struct PanelInfo {
    int32_t minX = 0;
    int32_t maxX = 0;
    int32_t minY = 0;
    int32_t maxY = 0;
    int32_t maxSlot = 0;
    bool valid = false;
};

struct RelayDeviceInfo {
    int uinputFd = -1;
    bool hasToolType = false;
    std::string relayName;
    PanelInfo panel;
};

struct TakeoverState {
    pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;

    // Session & generation counters
    int64_t sessionId = 0;
    bool sessionActive = false;
    bool stopRequested = false;
    std::atomic<int64_t> ownerGeneration{1};
    int64_t lastConfigGeneration = 0;

    // File descriptors
    int physicalFd = -1;
    int uinputFd = -1;
    int outFd = -1;
    int wakePipe[2] = {-1, -1};
    bool relayRequired = false;
    std::string physicalPath;
    std::string relayName;

    // Safety & interlock flags
    std::atomic<bool> grabAllowed{false};
    bool relayRegistered = false;
    bool grabbed = false;
    bool fatalError = false;
    bool resyncing = false;
    bool forwardingEnabled = true;
    bool hasToolType = false;
    std::string lastError;

    // Physical panel info (discovered on open)
    PanelInfo panel;

    // Display & gate coordinate transform (from configureTouchGate)
    int32_t cfgPanelMinX = 0;
    int32_t cfgPanelMinY = 0;
    int32_t cfgPanelRangeX = 1;
    int32_t cfgPanelRangeY = 1;
    int32_t screenW = 1;
    int32_t screenH = 1;
    int32_t rotation = 0;
    int32_t edgeX = 1;
    int32_t edgeY = 1;

    // Gate table
    NativeGate gates[kMaxGates];
    int gateCount = 0;

    // Slot tracking (Protocol B)
    int currentSlot = 0;
    SlotState slots[kMaxSlots];
    uint64_t prevActiveSlotMask = 0;
    uint64_t activeSlotMask = 0;
    int activeSlotCount = 0;
    uint8_t keyState[(KEY_MAX + 7) / 8] = {0};

    // Per-contact gate runtime state
    bool gateActive = false;
    bool gateDirectCapture = false;
    bool gateMatched = false;
    bool gateCommitted = false;
    bool touchForwarded = false;
    bool touchCancelled = false;
    bool inputPipelineClean = true;
    uint8_t gateTargetId = 0;
    int gatePrimarySlot = -1;
    int gateLockedPointerCount = 0;
    uint32_t gateAllowedFlags = 0;
    uint32_t gateMatchedFlags = 0;
    int64_t gateDownTimeMs = 0;
    int64_t gateStartedAtMs = 0;
    int32_t gateLastScreenX = 0;
    int32_t gateLastScreenY = 0;
    bool frameHasEvents = false;

    // Pending event queue (4096 x 24B input_event + timestamp)
    PendingEvent pending[kMaxPendingEvents];
    int pendingCount = 0;

    // Frame buffer (events accumulated before SYN_REPORT)
    struct input_event frameBuf[128];
    int frameBufCount = 0;

    // Backpressure / checkpoint state
    int64_t checkpointSeq = 0;
    bool checkpointPending = false;
    int64_t checkpointSentAtMs = 0;

    // Last emitted status to avoid redundant writes
    int lastEmittedReady = -1;
    int lastEmittedRelay = -1;
};

TakeoverState& globalState();

int64_t nowMonotonicMs();
void wakeLoopLocked(TakeoverState& st);
void writeControlLineLocked(TakeoverState& st, const char* line);
void emitReadyStateLocked(TakeoverState& st, bool force);
void emitOwnerLocked(TakeoverState& st);
void advanceOwnerLocked(TakeoverState& st, bool emit);

// relay_device.cpp
bool inspectTouchDevice(int fd, PanelInfo& outPanel);
bool createRelayDevice(int physicalFd, int64_t sessionId, RelayDeviceInfo& outInfo, std::string& outErr);
void destroyRelayDevice(int& uinputFd);
bool writeEventsToUinput(int uinputFd, const struct input_event* events, size_t count);
bool sendPalmCancelSequenceLocked(TakeoverState& st);
void syncInitialRelaySlots(int uinputFd, int maxSlot);

// touch_gate.cpp
void rotatePanelCoord(const TakeoverState& st, int32_t rawX, int32_t rawY, int32_t& outRotX, int32_t& outRotY);
void rotPanelToScreen(const TakeoverState& st, int32_t rotX, int32_t rotY, float& outScreenX, float& outScreenY);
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
    int32_t edgeY);
void resetGateStateLocked(TakeoverState& st);
bool releaseGateLocked(TakeoverState& st, bool allowReplay);
bool commitGateLocked(TakeoverState& st, int64_t session, int64_t ownerGen, uint32_t flag);
bool releaseGateExternalLocked(TakeoverState& st, int64_t session, int64_t ownerGen, int32_t expectedPointers);
int32_t getGateStatusLocked(TakeoverState& st, int64_t session, int64_t ownerGen);
bool setForwardingLocked(TakeoverState& st, int64_t session, int64_t ownerGen, bool forward);
int32_t prepareInputCancellationLocked(TakeoverState& st, int64_t session, int64_t ownerGen);
bool cancelForwardedTouchLocked(TakeoverState& st, int64_t session, int64_t ownerGen);
bool ownerCurrentLocked(const TakeoverState& st, int64_t session, int64_t ownerGen);
void handlePhysicalEventLocked(TakeoverState& st, const struct input_event& ev, int64_t nowMs);
void checkTimeoutsLocked(TakeoverState& st, int64_t nowMs);

// evdev_loop.cpp
int64_t beginSession();
int runSession(const std::vector<std::string>& devicePaths, int outFd, bool relayRequired, int64_t session);
void stopSession();
void setGrabAllowed(bool allowed);
void setRelayRegistered(int64_t session, bool registered);
bool isGrabbed();
void ackConsumer(int64_t session, int64_t ownerGen, int64_t checkpoint);
void failConsumer(int64_t session, int64_t ownerGen);
std::string getDiagnosticsString();

}  // namespace xgesture::takeover
