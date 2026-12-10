package justfatlard.map_plus_plus.mixin;

import justfatlard.map_plus_plus.SoundMarks;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every sound the server sends to players goes through one of these two: one at a place, one that
 * follows an entity. Every {@code playSound} overload comes down to them, so this is where the radar
 * learns what was heard. {@code except} is the player who made the sound, whose own client plays it
 * without being told.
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
}
