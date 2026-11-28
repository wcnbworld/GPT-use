package com.requiem.pet;

/** Stable scale for the shared content, preserving portrait/landscape aspect ratio. */
public final class CaptureSize {
    public final int width, height;
    private CaptureSize(int width, int height) { this.width = width; this.height = height; }
    public static CaptureSize of(int width, int height) {
        if (width < 1 || height < 1) throw new IllegalArgumentException("Invalid capture size");
        float scale = Math.min(1f, 1280f / Math.max(width, height));
        return new CaptureSize(Math.max(2, Math.round(width * scale)), Math.max(2, Math.round(height * scale)));
    }
    public boolean same(int width, int height) { return this.width == width && this.height == height; }
}
