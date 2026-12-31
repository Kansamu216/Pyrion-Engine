package dev.kansamu.instances;

/** CPU-only checks for instance dirty tracking and retry behavior. */
public final class RotorBatchUnitCheck {
    public static void main(String[] args) {
        failedUploadKeepsDirtyRange();
        swapRemovalMarksMovedInstance();
        System.out.println("RotorBatch passed: retry and swap removal");
    }

    private static void failedUploadKeepsDirtyRange() {
        var batch = new RotorBatch(1);
        batch.add();
        boolean failed = false;
        try {
            batch.upload(false, (offset, bytes) -> {
                throw new IllegalStateException("synthetic upload failure");
            });
        } catch (IllegalStateException expected) {
            failed = true;
        }
        require(failed, "synthetic upload must fail");

        int retried = batch.upload(false, (offset, bytes) -> {
            require(offset == 0, "retry offset");
            require(bytes.remaining() == RotorBatch.STRIDE, "retry size");
        });
        require(retried == RotorBatch.STRIDE, "dirty range must survive upload failure");
        require(batch.upload(false, (offset, bytes) -> {
            throw new AssertionError("successful retry must clear dirty range");
        }) == 0, "successful retry must clear dirty range");
    }

    private static void swapRemovalMarksMovedInstance() {
        var batch = new RotorBatch(2);
        var first = batch.add();
        var second = batch.add();
        first.update(1, 2, 3, 4, 0, 1, 0, 5, 0, 0, 0, 1, 0xff00ff00, 1, 2);
        second.update(6, 7, 8, 9, 0, 1, 0, 10, 0, 0, 0, 1, 0xff0000ff, 3, 4);
        batch.upload(false, (offset, bytes) -> {
        });

        first.remove();
        int moved = batch.upload(false, (offset, bytes) -> {
            require(offset == 0, "moved instance offset");
            require(bytes.remaining() == RotorBatch.STRIDE, "moved instance size");
            require(bytes.getInt(48) == 0xff0000ff, "moved instance payload");
        });
        require(moved == RotorBatch.STRIDE, "swap removal must upload moved instance");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
