package monster.east.matchaff.datafix.fix;

import com.mojang.datafixers.DataFix;
import com.mojang.datafixers.TypeRewriteRule;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.datafixers.types.Type;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jspecify.annotations.NullMarked;

public final class V11Migration extends DataFix {
	public V11Migration(Schema outputSchema) {
		super(outputSchema, false);
	}

	@NullMarked
	@Override
	protected TypeRewriteRule makeRule() {
		Type<?> root = getInputSchema().getType(MatchaDataFixSupport.ROOT);
		return writeFixAndRead("Matcha V11 silver item migration", root, root,
				data -> MatchaDataFixSupport.apply(data, V11Migration::migrate));
	}

	private static Tag migrate(Tag tag) {
		if (tag instanceof CompoundTag compound) {
			String id = compound.getStringOr("id", "");
			if (id.equals("minecraft:prismarine_shard")) compound.putString("id", "matcha:raw_silver");
			else if (id.equals("minecraft:prismarine_crystals")) compound.putString("id", "matcha:silver_bullion");
			for (String key : compound.keySet()) {
				if (!key.equals("minecraft:custom_data")) {
					Tag child = compound.get(key);
					if (child != null) migrate(child);
				}
			}
		} else if (tag instanceof ListTag list) {
			for (Tag child : list) migrate(child);
		}
		return tag;
	}
}
