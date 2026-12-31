package dev.kansamu.engine.material;

public enum MaterialPass {
    MAIN,
    SHADOW;

    public static MaterialPass fromShadow(boolean shadow) {
        return shadow ? SHADOW : MAIN;
    }
}
