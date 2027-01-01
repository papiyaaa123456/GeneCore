package com.genecore.foundation.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Immutable item id + count pair used by production buffers and settlement outputs. Pure data:
 * the runtime layer converts it to an {@code ItemStack}.
 */
public record ItemAmount(String itemId, int count) {
    public static final Codec<ItemAmount> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.fieldOf("item").forGetter(ItemAmount::itemId),
            Codec.INT.optionalFieldOf("count", 1).forGetter(ItemAmount::count)
    ).apply(inst, ItemAmount::new));

    public ItemAmount {
        itemId = itemId == null ? "" : itemId.trim();
        count = Math.max(0, count);
    }

    public boolean isEmpty() {
        return this.itemId.isEmpty() || this.count <= 0;
    }

    public ItemAmount plus(ItemAmount other) {
        if (other == null || other.isEmpty()) {
            return this;
        }
        if (this.isEmpty()) {
            return other;
        }
        if (!this.itemId.equals(other.itemId)) {
            throw new IllegalArgumentException("cannot merge different items: " + this.itemId + " + " + other.itemId);
        }
        return new ItemAmount(this.itemId, this.count + other.count);
    }

    public ItemAmount scaled(int factor) {
        return new ItemAmount(this.itemId, this.count * Math.max(0, factor));
    }
}
