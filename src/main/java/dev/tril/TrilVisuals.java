package dev.tril;

import dev.tril.config.Config;
import dev.tril.discord.DiscordRPC;
import dev.tril.game.Game;
import dev.tril.game.ItemScroller;
import dev.tril.ui.ArmorHud;
import dev.tril.ui.ClickScreen;
import dev.tril.ui.Overlay;
import dev.tril.ui.TargetItems;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import dev.tril.modules.Modules;
import dev.tril.render.CosmeticsRenderer;
import dev.tril.render.SkyDome;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;

public class TrilVisuals implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Config.load();
        DiscordRPC.start();
        LevelRenderEvents.COLLECT_SUBMITS.register(SkyDome::submit);
        LevelRenderEvents.COLLECT_SUBMITS.register(CosmeticsRenderer::submit);
        ClientTickEvents.END_CLIENT_TICK.register(Game::tick);
        ClientTickEvents.END_CLIENT_TICK.register(FtHelper::tick);
        ClientTickEvents.END_CLIENT_TICK.register(AucHelper::tick);
        ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> AucHelper.tooltip(stack, lines));
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
                ScreenEvents.afterExtract(screen).register((current, graphics, mouseX, mouseY, progress) ->
                        AucHelper.highlight(current, graphics)));
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            DiscordRPC.stop();
            Config.save();
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide() && entity instanceof LivingEntity living) Game.attack(living);
            return InteractionResult.PASS;
        });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
                ScreenMouseEvents.allowMouseScroll(screen).register((current, mouseX, mouseY, horizontal, vertical) -> {
                    if (current instanceof ClickScreen) {
                        Overlay.scrollGui(vertical);
                        return false;
                    }
                    return !ItemScroller.wheel(client, current, vertical);
                }));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("trilvisuals", "armor_items"),
                (graphics, delta) -> {
                    ArmorHud.hudPass(graphics);
                    TargetItems.hudPass(graphics);
                    FtHelper.hudPass(graphics);
                });
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) ->
                ScreenEvents.afterExtract(screen).register((current, graphics, mouseX, mouseY, progress) -> {
                    ArmorHud.editorPass(graphics);
                    TargetItems.editorPass(graphics);
                }));
        // hide the vanilla crosshair while ours is on
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (graphics, delta) -> {
            if (!Modules.CROSSHAIR.enabled) vanilla.extractRenderState(graphics, delta);
        });
    }
}
