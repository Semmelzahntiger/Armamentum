package com.semmelzahntiger.arms;

import com.semmelzahntiger.arms.client.events.ClientEventListeners;
import com.semmelzahntiger.arms.client.events.RenderRegistrationEvents;
import com.semmelzahntiger.arms.common.commands.CommandEvents;
import com.semmelzahntiger.arms.common.register.BlockEntityRegister;
import com.semmelzahntiger.arms.common.register.BlockRegister;
import com.semmelzahntiger.arms.common.register.EntityDataSerializerRegister;
import com.semmelzahntiger.arms.common.register.EntityRegister;
import com.semmelzahntiger.arms.common.register.ItemRegister;
import com.semmelzahntiger.arms.common.register.SoundRegister;
import com.semmelzahntiger.arms.core.misc.InstanceEventDistributor;
import com.semmelzahntiger.arms.core.simulate.SimulateEvents;
import com.semmelzahntiger.arms.core.simulate.chunks.SolidTable;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import util.DevAnnotationReporter;
import util.Temporary;
import net.neoforged.fml.ModList;
import org.objectweb.asm.Type;
import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import util.LogUtil;
import util.ServerTaskScheduler;
import util.WorkInProgress;

@Mod(Arms.MODID)
public class Arms {
    public static final String MODID = "arms";
    public static final Logger LOGGER = LogUtils.getLogger();
    private static final IEventBus GAME_BUS = NeoForge.EVENT_BUS;
    public Arms(IEventBus modEventBus, ModContainer modContainer) {
        DevAnnotationReporter.logWorkInProgress("arms");
        DevAnnotationReporter.logTemporary("arms");
        InstanceEventDistributor.subscribe(GAME_BUS);

        GAME_BUS.register(ClientEventListeners.class);
        GAME_BUS.register(ServerTaskScheduler.class);
        GAME_BUS.register(SimulateEvents.class);
        GAME_BUS.register(CommandEvents.class);

        modEventBus.register(RenderRegistrationEvents.class);
        modEventBus.addListener(Arms::onFMLSetup);

        EntityDataSerializerRegister.ENTITY_DATA_SERIALIZER_REGISTER.register(modEventBus);
        EntityRegister.ENTITY_REGISTER.register(modEventBus);
        BlockRegister.BLOCK_REGISTER.register(modEventBus);
        BlockEntityRegister.BLOCK_ENTITY_REGISTER.register(modEventBus);
        ItemRegister.ITEM_REGISTER.register(modEventBus);
        SoundRegister.SOUND_EVENTS.register(modEventBus);

    }

    @SubscribeEvent
    public static void onFMLSetup(FMLCommonSetupEvent event) {
        SolidTable.build();
    }
}
