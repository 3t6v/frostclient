package dev.frost.core;

/** Durability math for the armor HUD. maxDamage == 0 means the item has no durability. */
public record ArmorPiece(String slot, String itemId, int damage, int maxDamage) {
    public boolean hasDurability() { return maxDamage > 0; }
    public int remaining() { return hasDurability() ? Math.max(0, maxDamage - damage) : 0; }
    public int percent() {
        return hasDurability() ? Math.round(100f * remaining() / maxDamage) : 100;
    }
    public boolean isLow(int thresholdPercent) { return hasDurability() && percent() <= thresholdPercent; }
}
