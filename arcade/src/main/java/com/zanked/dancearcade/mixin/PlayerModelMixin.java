package com.zanked.dancearcade.mixin;

import com.zanked.dancearcade.block.ArcadeMachineBlockEntity;
import com.zanked.dancearcade.client.DanceInputHandler;
import com.zanked.dancearcade.game.SongRegistry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin<T extends LivingEntity> extends HumanoidModel<T> {
    public PlayerModelMixin(ModelPart root) { super(root); }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void dancearcade$animateDance(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (!(entity instanceof Player player)) return;
        ArcadeMachineBlockEntity machine = DanceInputHandler.findActiveMachine(player);
        if (machine == null) return;

        SongRegistry.Song song = SongRegistry.get(machine.getSongIndex());
        // Silky continuous sub-tick beat phase using ageInTicks!
        float beat = (ageInTicks / 20.0f) * (song.bpm() / 60.0f);
        float groove   = Mth.sin(beat * (float) Math.PI * 2.0f);       // 1x per beat bounce
        float sway     = Mth.sin(beat * (float) Math.PI);              // Left-Right 2-beat groove sway
        float counter  = Mth.cos(beat * (float) Math.PI);              // Smooth phase offset for shoulders/hips

        int lane = machine.getLastHitLane();
        float rawPose = Mth.clamp(machine.getDancePoseTimer() / 16.0f, 0.0f, 1.0f);
        float pose = rawPose * rawPose * (3.0f - 2.0f * rawPose);      // Smoothstep easing!

        // Natural rhythmic groove base: subtle head nod, relaxed hip sway, rhythmic shoulder pop!
        this.head.xRot = 0.04f + Math.max(0f, groove) * 0.14f;
        this.head.yRot = sway * 0.12f;
        this.head.zRot = -sway * 0.09f;

        this.body.xRot = 0.05f + Math.max(0f, groove) * 0.06f;
        this.body.yRot = sway * 0.22f;
        this.body.zRot = sway * 0.08f;

        // Smooth flowing hip-hop/pop arms (never stiff!)
        float lArmX = -0.68f + counter * 0.34f;
        float rArmX = -0.68f - counter * 0.34f;
        float lArmZ = -0.26f - Math.abs(sway) * 0.22f;
        float rArmZ =  0.26f + Math.abs(sway) * 0.22f;
        float lArmY =  0.18f * sway;
        float rArmY =  0.18f * sway;

        // Smooth rhythmic footwork stepping on the pads!
        float lLegX =  sway * 0.28f;
        float rLegX = -sway * 0.28f;
        float lLegZ =  0.07f + Math.max(0f, -sway) * 0.10f;
        float rLegZ = -0.07f - Math.max(0f,  sway) * 0.10f;

        // 4 Expressive, Stylish Choreographed Moves triggered on arrow hits!
        switch (lane) {
            case 0 -> { // LEFT: Cool side-step slide + right arm wave across!
                this.body.yRot = Mth.lerp(pose, this.body.yRot, -0.34f);
                this.body.zRot = Mth.lerp(pose, this.body.zRot, -0.11f);
                lLegZ = Mth.lerp(pose, lLegZ,  0.34f);
                lLegX = Mth.lerp(pose, lLegX, -0.18f);
                rArmX = Mth.lerp(pose, rArmX, -1.35f);
                rArmY = Mth.lerp(pose, rArmY, -0.45f);
                lArmX = Mth.lerp(pose, lArmX, -0.35f);
                lArmZ = Mth.lerp(pose, lArmZ, -0.48f);
            }
            case 1 -> { // DOWN: Stylish low hip-hop bounce dip + double arm pump!
                this.body.xRot = Mth.lerp(pose, this.body.xRot,  0.16f);
                this.head.xRot = Mth.lerp(pose, this.head.xRot,  0.22f);
                lLegX = Mth.lerp(pose, lLegX,  0.38f);
                rLegX = Mth.lerp(pose, rLegX, -0.26f);
                lArmX = Mth.lerp(pose, lArmX, -0.95f);
                rArmX = Mth.lerp(pose, rArmX, -0.95f);
                lArmZ = Mth.lerp(pose, lArmZ, -0.42f);
                rArmZ = Mth.lerp(pose, rArmZ,  0.42f);
            }
            case 2 -> { // UP: Energetic Star Pose + sky fist-pump!
                this.body.xRot = Mth.lerp(pose, this.body.xRot, -0.06f);
                this.head.xRot = Mth.lerp(pose, this.head.xRot, -0.14f);
                lArmX = Mth.lerp(pose, lArmX, -2.35f);
                rArmX = Mth.lerp(pose, rArmX, -2.35f);
                lArmZ = Mth.lerp(pose, lArmZ, -0.38f);
                rArmZ = Mth.lerp(pose, rArmZ,  0.38f);
                lLegX = Mth.lerp(pose, lLegX, -0.34f);
                rLegX = Mth.lerp(pose, rLegX,  0.22f);
            }
            case 3 -> { // RIGHT: Funky groove lean + left arm sweep!
                this.body.yRot = Mth.lerp(pose, this.body.yRot,  0.34f);
                this.body.zRot = Mth.lerp(pose, this.body.zRot,  0.11f);
                rLegZ = Mth.lerp(pose, rLegZ, -0.34f);
                rLegX = Mth.lerp(pose, rLegX, -0.18f);
                lArmX = Mth.lerp(pose, lArmX, -1.35f);
                lArmY = Mth.lerp(pose, lArmY,  0.45f);
                rArmX = Mth.lerp(pose, rArmX, -0.35f);
                rArmZ = Mth.lerp(pose, rArmZ,  0.48f);
            }
        }

        this.leftArm.xRot = lArmX; this.rightArm.xRot = rArmX;
        this.leftArm.yRot = lArmY; this.rightArm.yRot = rArmY;
        this.leftArm.zRot = lArmZ; this.rightArm.zRot = rArmZ;
        this.leftLeg.xRot = lLegX; this.rightLeg.xRot = rLegX;
        this.leftLeg.zRot = lLegZ; this.rightLeg.zRot = rLegZ;

        PlayerModel<?> self = (PlayerModel<?>) (Object) this;
        self.leftPants.copyFrom(this.leftLeg);
        self.rightPants.copyFrom(this.rightLeg);
        self.leftSleeve.copyFrom(this.leftArm);
        self.rightSleeve.copyFrom(this.rightArm);
        self.jacket.copyFrom(this.body);
        self.hat.copyFrom(this.head);
    }
}
