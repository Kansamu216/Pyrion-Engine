package dev.kansamu.link.iris.backend;

import dev.engine_room.flywheel.backend.engine.LightStorage;
import dev.engine_room.flywheel.backend.engine.instancing.InstancedLight;
import dev.kansamu.link.iris.mixin.flw.LightChanges;
import dev.kansamu.link.iris.mixin.flw.LightSections;
import static dev.engine_room.flywheel.backend.engine.LightStorage.SECTION_SIZE_BYTES;

/** Only called by WorkshopDraws, after Flywheel joins the lighting jobs. */
final class SectionUpload {
    private SectionUpload() {}
    static void flush(InstancedLight light, LightStorage storage) {
        var changed = ((LightChanges)(Object)storage).pyrion$changed();
        if (!changed.isEmpty()) {
            BridgeFrameContract.noteLightWrite();
            var gpu = ((LightSections)(Object)light).pyrion$sections();
            int n = storage.capacity();
            long bytes = (long)n * SECTION_SIZE_BYTES;
            // On resize, dense updates or high fragmentation, keep Flywheel's full upload.
            if (gpu.size() == bytes && changed.length() <= n && changed.cardinality() <= Math.min(n / 3, 32)) {
                long sent = 0;
                for (int start = changed.nextSetBit(0); start >= 0; ) {
                    int end = changed.nextClearBit(start);
                    long length = (long)(end - start) * SECTION_SIZE_BYTES;
                    gpu.uploadSpan((long)start * SECTION_SIZE_BYTES, storage.arena.indexToPointer(start), length);
                    sent += length;
                    start = changed.nextSetBit(end);
                }
                changed.clear();
                PyrionBackend.savedSectionBytes += bytes - sent;
            }
        }
        // Still rebuild the LUT, including frames where only the section addresses changed.
        light.flush(storage);
    }
}
