package com.ns.taczsoundfix.mixin;

import com.ns.taczsoundfix.client.ActionScope;
import com.ns.taczsoundfix.client.SoundTracker;
import com.tacz.guns.client.resource.GunDisplayInstance;
import com.tacz.guns.client.sound.GunSoundInstance;
import com.tacz.guns.client.sound.SoundPlayManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 采集 TACZ 造出来的每一段声音。
 *
 * <p>TACZ 里所有客户端音效最终都汇聚到
 * {@code SoundPlayManager#playClientSound(Entity, ResourceLocation, float, float, int, boolean, int, boolean, boolean)}，
 * 在这里拿到「实例 + 主人 + 音效 id」是最省事、也最不容易随版本变化而失配的位置。
 *
 * <p>另外给检视/换弹/拉栓/卸弹这四个动作开一个窗口（{@link ActionScope}）：
 * 它们都是「先出声、后起动画」，需要知道随后起来的是哪段动画。
 */
@Mixin(value = SoundPlayManager.class, remap = false)
public abstract class SoundPlayManagerMixin {

    @Inject(
            method = "playClientSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/resources/ResourceLocation;FFIZIZZ)Lcom/tacz/guns/client/sound/GunSoundInstance;",
            at = @At("RETURN"),
            remap = false)
    private static void taczsoundfix$onClientSound(Entity entity,
                                                  ResourceLocation name,
                                                  float volume,
                                                  float pitch,
                                                  int distance,
                                                  boolean mono,
                                                  int concurrencyLimit,
                                                  boolean trackEntity,
                                                  boolean relative,
                                                  CallbackInfoReturnable<GunSoundInstance> cir) {
        GunSoundInstance instance = cir.getReturnValue();
        if (instance != null) {
            SoundTracker.onSoundPlayed(instance, entity, name);
        }
    }

    // --- 检视 ---

    @Inject(method = "playInspectSound(Lnet/minecraft/world/entity/LivingEntity;Lcom/tacz/guns/client/resource/GunDisplayInstance;Z)V",
            at = @At("HEAD"), remap = false)
    private static void taczsoundfix$inspectHead(LivingEntity entity, GunDisplayInstance display, boolean noAmmo, CallbackInfo ci) {
        ActionScope.begin();
    }

    @Inject(method = "playInspectSound(Lnet/minecraft/world/entity/LivingEntity;Lcom/tacz/guns/client/resource/GunDisplayInstance;Z)V",
            at = @At("RETURN"), remap = false)
    private static void taczsoundfix$inspectReturn(LivingEntity entity, GunDisplayInstance display, boolean noAmmo, CallbackInfo ci) {
        ActionScope.end();
    }

    // --- 换弹 ---

    @Inject(method = "playReloadSound(Lnet/minecraft/world/entity/LivingEntity;Lcom/tacz/guns/client/resource/GunDisplayInstance;Z)V",
            at = @At("HEAD"), remap = false)
    private static void taczsoundfix$reloadHead(LivingEntity entity, GunDisplayInstance display, boolean noAmmo, CallbackInfo ci) {
        ActionScope.begin();
    }

    @Inject(method = "playReloadSound(Lnet/minecraft/world/entity/LivingEntity;Lcom/tacz/guns/client/resource/GunDisplayInstance;Z)V",
            at = @At("RETURN"), remap = false)
    private static void taczsoundfix$reloadReturn(LivingEntity entity, GunDisplayInstance display, boolean noAmmo, CallbackInfo ci) {
        ActionScope.end();
    }

    // --- 拉栓 ---

    @Inject(method = "playBoltSound(Lnet/minecraft/world/entity/LivingEntity;Lcom/tacz/guns/client/resource/GunDisplayInstance;)V",
            at = @At("HEAD"), remap = false)
    private static void taczsoundfix$boltHead(LivingEntity entity, GunDisplayInstance display, CallbackInfo ci) {
        ActionScope.begin();
    }

    @Inject(method = "playBoltSound(Lnet/minecraft/world/entity/LivingEntity;Lcom/tacz/guns/client/resource/GunDisplayInstance;)V",
            at = @At("RETURN"), remap = false)
    private static void taczsoundfix$boltReturn(LivingEntity entity, GunDisplayInstance display, CallbackInfo ci) {
        ActionScope.end();
    }

    // --- 卸弹 ---

    @Inject(method = "playUnloadSound(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/resources/ResourceLocation;)V",
            at = @At("HEAD"), remap = false)
    private static void taczsoundfix$unloadHead(LivingEntity entity, ResourceLocation gunId, ResourceLocation gunDisplayId, CallbackInfo ci) {
        ActionScope.begin();
    }

    @Inject(method = "playUnloadSound(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/resources/ResourceLocation;)V",
            at = @At("RETURN"), remap = false)
    private static void taczsoundfix$unloadReturn(LivingEntity entity, ResourceLocation gunId, ResourceLocation gunDisplayId, CallbackInfo ci) {
        ActionScope.end();
    }
}
