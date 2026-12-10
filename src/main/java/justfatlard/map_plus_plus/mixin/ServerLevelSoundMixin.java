package justfatlard.map_plus_plus.mixin;

import justfatlard.map_plus_plus.SoundMarks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ExplosionParticleInfo;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every sound the server sends to players goes through one of these: a sound at a place, one that
 * follows an entity, a level event (a block breaking, a dispenser firing), whose sound the client plays
 * on being told, and an explosion, whose sound rides in its own packet. Every {@code playSound} overload
 * comes down to the first two, so this is where the radar learns what was heard. {@code except} is the
 * player who made the sound, whose own client plays it without being told.
 */
@Mixin(ServerLevel.class)
public class ServerLevelSoundMixin {
	@Inject(method = "playSeededSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
		at = @At("HEAD"))
	private void mapPlusPlus$heardAt(Entity except, double x, double y, double z, Holder<SoundEvent> sound,
	                                 SoundSource source, float volume, float pitch, long seed, CallbackInfo ci) {
		SoundMarks.sent((ServerLevel) (Object) this, except, x, y, z, sound, source, volume);
	}

	@Inject(method = "playSeededSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
		at = @At("HEAD"))
	private void mapPlusPlus$heardFrom(Entity except, Entity from, Holder<SoundEvent> sound,
	                                   SoundSource source, float volume, float pitch, long seed, CallbackInfo ci) {
		SoundMarks.sent((ServerLevel) (Object) this, except, from.getX(), from.getY(), from.getZ(), sound, source, volume);
	}

	@Inject(method = "levelEvent(Lnet/minecraft/world/entity/Entity;ILnet/minecraft/core/BlockPos;I)V", at = @At("HEAD"))
	private void mapPlusPlus$heardEvent(Entity except, int event, BlockPos pos, int data, CallbackInfo ci) {
		SoundMarks.levelEvent((ServerLevel) (Object) this, except, event, pos);
	}

	@Inject(method = "explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/util/random/WeightedList;Lnet/minecraft/core/Holder;)V",
		at = @At("HEAD"))
	private void mapPlusPlus$heardExplosion(Entity source, DamageSource damage, ExplosionDamageCalculator calculator,
	                                        double x, double y, double z, float radius, boolean fire,
	                                        Level.ExplosionInteraction interaction, ParticleOptions small, ParticleOptions large,
	                                        WeightedList<ExplosionParticleInfo> blocks, Holder<SoundEvent> sound, CallbackInfo ci) {
		SoundMarks.exploded((ServerLevel) (Object) this, source, x, y, z);
	}
}
