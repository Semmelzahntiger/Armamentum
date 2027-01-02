package com.semmelzahntiger.arms.common.commands;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.semmelzahntiger.arms.common.entities.TestSimulatableProjectile;
import com.semmelzahntiger.arms.common.register.EntityRegister;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Shoots a test projectile from the eyes of the executing entity in the direction it's looking.
 */
public class CreateSimulatedProjectile implements Command {
    // Every block on the way of one tick gets checked, so a huge speed would freeze the server
    private static final float MAX_SPEED = 500;

    @Override
    public String getCommandName() {
        return "createsimulatedprojectile";
    }

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> buildCommand(LiteralArgumentBuilder<CommandSourceStack> builder) {
        return builder.requires(source -> source.hasPermission(2))
                // Blocks per tick
                .then(Commands.argument("speed", FloatArgumentType.floatArg(0, MAX_SPEED))
                        .executes(ctx -> shoot(ctx.getSource(), ctx.getSource().getEntityOrException(), FloatArgumentType.getFloat(ctx, "speed"))));
    }

    private static int shoot(CommandSourceStack source, Entity shooter, float speed) {
        ServerLevel level = source.getLevel();
        Vec3 direction = shooter.getLookAngle();

        TestSimulatableProjectile projectile = new TestSimulatableProjectile(EntityRegister.TEST_SIMULATABLE_PROJECTILE.get(), level);
        projectile.setOwner(shooter);
        projectile.setPos(shooter.getEyePosition());
        projectile.shoot(direction.x, direction.y, direction.z, speed, 0);
        if(!level.addFreshEntity(projectile)) {
            source.sendFailure(Component.literal("Couldn't spawn the projectile"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Projectile created with a speed of " + speed + " blocks per tick"), false);
        return 1;
    }
}
