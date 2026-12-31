package dev.kansamu.rendering.a;

public record RenderPlan(
        SharedFrame frame,
        PassBinding mainBinding,
        PassBinding shadowBinding,
        PassPlan main,
        PassPlan shadow,
        FrameLifecycle lifecycle
) {
    public RenderPlan(SharedFrame frame, PassBinding mainBinding, PassBinding shadowBinding,
                      PassPlan main, PassPlan shadow) {
        this(frame, mainBinding, shadowBinding, main, shadow, FrameLifecycle.open(frame));
    }

    public RenderPlan {
        if (lifecycle.frame() != frame) {
            throw new IllegalArgumentException("lifecycle must belong to the plan frame");
        }
    }

    public PassBinding read(PassKind pass) {
        var read = lifecycle.read(pass);
        var binding = pass == PassKind.MAIN ? mainBinding : shadowBinding;
        binding.verifyRead(read);
        return binding;
    }

    public void endFrame() {
        lifecycle.endFrame();
    }

    public void verifySharedFrame() {
        mainBinding.verifyFor(frame);
        shadowBinding.verifyFor(frame);
        if (mainBinding.pass() != PassKind.MAIN || shadowBinding.pass() != PassKind.SHADOW) {
            throw new IllegalStateException("pass labels do not match bindings");
        }
    }
}
