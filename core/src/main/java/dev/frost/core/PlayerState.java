package dev.frost.core;

/** What the Minecraft adapter reports each tick. Core HUD elements only read this. */
public final class PlayerState {
    public boolean inWorld;
    public double x, y, z;
    public int pingMs = -1;
    public boolean forward, left, back, right, jump, sneak, sprint;
    public boolean leftDown, rightDown;                           // raw mouse buttons (for click detection)
    /** head, chest, legs, feet; null when the slot is empty. */
    public final ArmorPiece[] armor = new ArmorPiece[4];
}
