package monster.east.matchaff.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/** Per-stack equipment experience; absent on equipment that has not been honed. */
public record HoningProgress(int xp, int level) {
	public static final Codec<HoningProgress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, Integer.MAX_VALUE).fieldOf("xp").forGetter(HoningProgress::xp),
			Codec.intRange(0, 6).fieldOf("level").forGetter(HoningProgress::level)
	).apply(instance, HoningProgress::new));
	public static final DataComponentType<HoningProgress> TYPE = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE, Identifier.fromNamespaceAndPath("matcha", "honing"),
			DataComponentType.<HoningProgress>builder().persistent(CODEC)
					.networkSynchronized(StreamCodec.composite(ByteBufCodecs.VAR_INT, HoningProgress::xp,
							ByteBufCodecs.VAR_INT, HoningProgress::level, HoningProgress::new)).build());

	public static void init() {}
}
