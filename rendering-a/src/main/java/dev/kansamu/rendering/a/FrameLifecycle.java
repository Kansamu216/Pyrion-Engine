package dev.kansamu.rendering.a;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;

/**
 * CPU-only guard for the lifetime of one shared frame snapshot.
 *
 * <p>Iris renders the shadow pass before the main pass. Both passes read the
 * same immutable instance and pose revisions. The guard makes that order and
 * the end of the frame explicit without touching OpenGL state.</p>
 */
public final class FrameLifecycle {
    private static final List<PassKind> DEFAULT_ORDER = List.of(PassKind.SHADOW, PassKind.MAIN);

    private final SharedFrame frame;
    private final List<PassKind> passOrder;
    private final EnumSet<PassKind> readPasses = EnumSet.noneOf(PassKind.class);
    private int nextPass;
    private boolean ended;

    private FrameLifecycle(SharedFrame frame, List<PassKind> passOrder) {
        this.frame = Objects.requireNonNull(frame);
        this.passOrder = validateOrder(passOrder);
    }

    public static FrameLifecycle open(SharedFrame frame) {
        return new FrameLifecycle(frame, DEFAULT_ORDER);
    }

    public static FrameLifecycle openMain(SharedFrame frame) {
        return new FrameLifecycle(frame, List.of(PassKind.MAIN));
    }

    public static FrameLifecycle open(SharedFrame frame, List<PassKind> passOrder) {
        return new FrameLifecycle(frame, passOrder);
    }

    public SharedFrame frame() {
        return frame;
    }

    public List<PassKind> passOrder() {
        return passOrder;
    }

    public PassRead read(PassKind pass) {
        requireOpen();
        Objects.requireNonNull(pass);
        if (nextPass >= passOrder.size() || passOrder.get(nextPass) != pass) {
            throw new IllegalStateException("pass read out of order, expected "
                    + (nextPass < passOrder.size() ? passOrder.get(nextPass) : "end")
                    + " but received " + pass);
        }
        if (!readPasses.add(pass)) {
            throw new IllegalStateException("pass was read twice in one frame: " + pass);
        }
        nextPass++;
        return new PassRead(this, frame, pass, frame.instanceMirrorRevision(), frame.poseRevision());
    }

    public void verifyActive(SharedFrame candidate) {
        requireOpen();
        if (candidate != frame || candidate.frameId() != frame.frameId()
                || candidate.instanceMirrorRevision() != frame.instanceMirrorRevision()
                || candidate.poseRevision() != frame.poseRevision()
                || candidate.lightRevision() != frame.lightRevision()) {
            throw new IllegalStateException("pass is using a stale frame snapshot");
        }
    }

    public void endFrame() {
        requireOpen();
        if (nextPass != passOrder.size()) {
            throw new IllegalStateException("frame ended before all passes were read");
        }
        ended = true;
    }

    public boolean ended() {
        return ended;
    }

    private void requireOpen() {
        if (ended) {
            throw new IllegalStateException("frame has already ended");
        }
    }

    private static List<PassKind> validateOrder(List<PassKind> order) {
        Objects.requireNonNull(order);
        if (order.isEmpty() || order.size() > PassKind.values().length
                || order.stream().anyMatch(Objects::isNull)
                || order.stream().distinct().count() != order.size()) {
            throw new IllegalArgumentException("pass order must contain each selected pass once");
        }
        return List.copyOf(order);
    }

    public record PassRead(
            FrameLifecycle lifecycle,
            SharedFrame frame,
            PassKind pass,
            long instanceMirrorRevision,
            long poseRevision
    ) {
        public PassRead {
            Objects.requireNonNull(lifecycle);
            Objects.requireNonNull(frame);
            Objects.requireNonNull(pass);
        }

        public void verifyFor(SharedFrame expected) {
            lifecycle.verifyActive(expected);
            if (frame != expected || instanceMirrorRevision != expected.instanceMirrorRevision()
                    || poseRevision != expected.poseRevision()) {
                throw new IllegalStateException("pass read does not match the active frame");
            }
        }
    }
}
