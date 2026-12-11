package monster.east.matchaff.mechanic;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.theme.IThemeHelper;

public final class CowGrazingJadeClientProvider implements IEntityComponentProvider {
	public static final CowGrazingJadeClientProvider INSTANCE = new CowGrazingJadeClientProvider();

	private CowGrazingJadeClientProvider() {}

	@Override
	public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
		var data = accessor.getServerData();
		if (!data.contains(MatchaJadePlugin.CowGrazingProvider.DATA_KEY)) return;
		int remaining = data.getIntOr(MatchaJadePlugin.CowGrazingProvider.DATA_KEY, 0);
		var line = remaining > 0
				? Component.translatable("tooltip.matcha.cow.grazing_cooldown", IThemeHelper.get().seconds(remaining, accessor.tickRate()))
				: Component.translatable("tooltip.matcha.cow.grazing_ready");
		tooltip.add(line.withStyle(ChatFormatting.GRAY));
	}

	@Override
	public Identifier getUid() { return MatchaJadePlugin.CowGrazingProvider.UID; }
}
