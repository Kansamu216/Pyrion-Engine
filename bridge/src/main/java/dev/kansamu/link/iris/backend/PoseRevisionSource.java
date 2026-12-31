package dev.kansamu.link.iris.backend;

/**
 * Supplies the revision of the real pose data used by the bridge.
 *
 * <p>The value must be non-negative. The owner of the pose data is responsible
 * for advancing it when that data changes. Returning a stable value is valid
 * when the pose has not changed.</p>
 */
@FunctionalInterface
public interface PoseRevisionSource {
    long revision();
}
