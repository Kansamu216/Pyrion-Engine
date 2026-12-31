package dev.kansamu.engine.material;

import java.util.Map;

/**
 * Dependency-free unit-style verification invoked by Gradle's check task.
 */
public final class MaterialCapabilityUnitCheck {
    private MaterialCapabilityUnitCheck() {
    }

    public static void main(String[] args) {
        testDefaultsAndPassIsolation();
        testStateTransitionsAndReasonCounts();
        testStructuredOutputAndReset();
        System.out.println("Material capability unit check passed");
    }

    private static void testDefaultsAndPassIsolation() {
        MaterialCapabilityRecorder recorder = new MaterialCapabilityRecorder();
        assertEquals(MaterialCapabilityStatus.absent(),
                recorder.status(MaterialPass.MAIN, MaterialCapability.DRAW_FLAGS),
                "default main capability");
        assertEquals(MaterialCapabilityStatus.absent(),
                recorder.status(MaterialPass.SHADOW, MaterialCapability.DRAW_FLAGS),
                "default shadow capability");

        recorder.recordDraw(MaterialPass.MAIN, MaterialCapability.DRAW_FLAGS,
                MaterialCapabilityState.ABSENT, MaterialReasonCode.FLAGS_DISABLED);
        MaterialCapabilitySnapshot snapshot = recorder.snapshot();
        assertEquals(1L, snapshot.totalDrawCount(), "main draw count");
        assertEquals(0L, snapshot.passes().get(MaterialPass.MAIN).failedDrawCount(),
                "main failure count");
        assertEquals(1L, snapshot.passes().get(MaterialPass.MAIN).reasonCounts()
                .get(MaterialReasonCode.FLAGS_DISABLED), "main reason count");
        assertEquals(0L, snapshot.passes().get(MaterialPass.SHADOW).drawCount(),
                "shadow remains independent");
    }

    private static void testStateTransitionsAndReasonCounts() {
        MaterialCapabilityRecorder recorder = new MaterialCapabilityRecorder();
        recorder.recordDraw(MaterialPass.MAIN, MaterialCapability.DRAW_FLAGS,
                MaterialCapabilityState.AVAILABLE, MaterialReasonCode.NONE);
        assertEquals(MaterialCapabilityState.AVAILABLE,
                recorder.status(MaterialPass.MAIN, MaterialCapability.DRAW_FLAGS).state(),
                "available transition");

        recorder.recordDraw(MaterialPass.MAIN, MaterialCapability.DRAW_FLAGS,
                MaterialCapabilityState.ACTIVE, MaterialReasonCode.NONE);
        assertEquals(MaterialCapabilityState.ACTIVE,
                recorder.status(MaterialPass.MAIN, MaterialCapability.DRAW_FLAGS).state(),
                "active transition");

        recorder.recordFailure(MaterialPass.SHADOW, MaterialReasonCode.PROGRAM_LINK_FAILED);
        MaterialCapabilitySnapshot snapshot = recorder.snapshot();
        MaterialPassSnapshot shadow = snapshot.passes().get(MaterialPass.SHADOW);
        assertEquals(MaterialCapabilityState.FAILED,
                recorder.status(MaterialPass.SHADOW, MaterialCapability.DRAW_FLAGS).state(),
                "failed shadow state");
        assertEquals(MaterialReasonCode.PROGRAM_LINK_FAILED, shadow.lastReason(),
                "shadow last reason");
        assertEquals(1L, shadow.reasonCounts().get(MaterialReasonCode.PROGRAM_LINK_FAILED),
                "shadow failure reason count");
        assertEquals(1L, snapshot.totalFailureCount(), "total failure count");
    }

    private static void testStructuredOutputAndReset() {
        MaterialCapabilityRecorder recorder = new MaterialCapabilityRecorder();
        recorder.recordDraw(MaterialPass.MAIN, MaterialCapability.DRAW_FLAGS,
                MaterialCapabilityState.ABSENT, MaterialReasonCode.FLAGS_DISABLED);
        recorder.recordFailure(MaterialPass.SHADOW, MaterialReasonCode.UNIFORM_MISSING);

        String output = recorder.structuredSummary();
        assertContains(output, "\"materialCapability\"", "structured root");
        assertContains(output, "\"main\"", "main pass");
        assertContains(output, "\"shadow\"", "shadow pass");
        assertContains(output, "\"FLAGS_DISABLED\":1", "main reason");
        assertContains(output, "\"UNIFORM_MISSING\":1", "shadow reason");
        assertContains(output, "\"state\":\"FAILED\"", "failed state");

        Map<MaterialPass, MaterialPassSnapshot> passes = recorder.snapshot().passes();
        if (passes.size() != MaterialPass.values().length) {
            throw new AssertionError("snapshot must retain both pass entries");
        }
        recorder.reset();
        assertEquals(0L, recorder.snapshot().totalDrawCount(), "reset draw count");
        assertEquals(MaterialReasonCode.NONE,
                recorder.snapshot().passes().get(MaterialPass.MAIN).lastReason(),
                "reset reason");
    }

    private static void assertContains(String value, String expected, String label) {
        if (!value.contains(expected)) {
            throw new AssertionError(label + " missing " + expected + " in " + value);
        }
    }

    private static void assertEquals(Object expected, Object actual, String label) {
        if (!expected.equals(actual)) {
            throw new AssertionError(label + " expected " + expected + " but was " + actual);
        }
    }
}
