package com.requiem.pet;

/** Positions a reply beside its pet, using the same window coordinate space. */
final class BubblePlacement {
    static int[] calculate(int screenWidth, int screenHeight, int petX, int petY,
                           int petWidth, int petHeight, int bubbleWidth, int bubbleHeight, int gap) {
        int x = clamp(petX + petWidth / 2 - bubbleWidth / 2, screenWidth - bubbleWidth);
        int above = petY - bubbleHeight - gap;
        int below = petY + petHeight + gap;
        int y;
        if (above >= 0) y = above;
        else if (below + bubbleHeight <= screenHeight) y = below;
        else y = petY >= screenHeight - petY - petHeight ? above : below;
        return new int[] { x, clamp(y, screenHeight - bubbleHeight) };
    }

    private static int clamp(int value, int maximum) {
        return Math.max(0, Math.min(value, Math.max(0, maximum)));
    }

    static boolean pointsUp(int bubbleY, int bubbleHeight, int petY, int petHeight) {
        return bubbleY + bubbleHeight / 2 >= petY + petHeight / 2;
    }

    static int pointerX(int petCenterX, int bubbleX, int bubbleWidth, int cornerInset) {
        if (bubbleWidth <= 2 * cornerInset) return bubbleWidth / 2;
        return Math.max(cornerInset, Math.min(petCenterX - bubbleX, bubbleWidth - cornerInset));
    }
}
