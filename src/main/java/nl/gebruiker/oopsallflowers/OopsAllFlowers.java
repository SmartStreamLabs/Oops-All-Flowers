package nl.gebruiker.oopsallflowers;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(OopsAllFlowers.MODID)
public class OopsAllFlowers {
    public static final String MODID = "oopsallflowers";
    public static final Logger LOGGER = LogUtils.getLogger();

    public OopsAllFlowers(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, OopsAllFlowersConfig.SPEC, "oopsallflowers-common.toml");
        NeoForge.EVENT_BUS.register(new PlantBlockPlacementHandler());
    }
}
