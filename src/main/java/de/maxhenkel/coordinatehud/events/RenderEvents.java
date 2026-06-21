package de.maxhenkel.coordinatehud.events;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import de.maxhenkel.coordinatehud.CoordinateHUD;
import de.maxhenkel.coordinatehud.Waypoint;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class RenderEvents {

    private static final Minecraft mc = Minecraft.getInstance();
    private static final Identifier COLOR_LOCATION = Identifier.fromNamespaceAndPath(CoordinateHUD.MODID, "textures/icons/waypoint_color.png");
    private static final Identifier OVERLAY_LOCATION = Identifier.fromNamespaceAndPath(CoordinateHUD.MODID, "textures/icons/waypoint_overlay.png");

    public static void render(PoseStack stack, LevelRenderState levelRenderState, SubmitNodeCollector submitNodeCollector) {
        if (mc.gui.hud.isHidden()) {
            return;
        }
        if (CoordinateHUD.CLIENT_CONFIG.hideHud.get()) {
            return;
        }

        Vec3 position = mc.gameRenderer.mainCamera().position();
        Camera mainCamera = mc.gameRenderer.mainCamera();

        List<Waypoint> activeWaypoints = CoordinateHUD.WAYPOINT_STORE.getActiveWaypoints();

        stack.pushPose();
        stack.translate(-position.x, -position.y, -position.z);

        Identifier currentDimension = null;
        if (mc.level != null) {
            currentDimension = mc.level.dimension().identifier();
        }

        for (Waypoint waypoint : activeWaypoints) {
            if (!waypoint.getDimension().identifier().equals(currentDimension)) {
                continue;
            }
            stack.pushPose();
            renderWaypoint(submitNodeCollector, mc, stack, mainCamera, waypoint);
            stack.popPose();
        }
        stack.popPose();
    }

    public static void renderWaypoint(SubmitNodeCollector collector, Minecraft minecraft, PoseStack stack, Camera mainCamera, Waypoint waypoint) {
        Font font = minecraft.font;
        Vec3 waypointPos = getFakePos(mainCamera, Vec3.atCenterOf(waypoint.getPos()));
        stack.translate(waypointPos.x, waypointPos.y, waypointPos.z);
        stack.pushPose();

        stack.mulPose(Axis.YP.rotationDegrees(180F - mainCamera.yRot()));
        stack.mulPose(Axis.XP.rotationDegrees(-mainCamera.xRot()));

        collector.submitCustomGeometry(stack, RenderTypes.textSeeThrough(COLOR_LOCATION), (pose, vertexConsumer) -> {
            vertex(vertexConsumer, pose, -0.5F, -0.5F, 0F, 0F, 1F, waypoint.getColor(), 0.5F);
            vertex(vertexConsumer, pose, 0.5F, -0.5F, 0F, 1F, 1F, waypoint.getColor(), 0.5F);
            vertex(vertexConsumer, pose, 0.5F, 0.5F, 0F, 1F, 0F, waypoint.getColor(), 0.5F);
            vertex(vertexConsumer, pose, -0.5F, 0.5F, 0F, 0F, 0F, waypoint.getColor(), 0.5F);
        });

        collector.submitCustomGeometry(stack, RenderTypes.textSeeThrough(OVERLAY_LOCATION), (pose, vertexConsumer) -> {
            vertex(vertexConsumer, pose, -0.5F, -0.5F, 0F, 0F, 1F, 0xFFFFFF, 0.5F);
            vertex(vertexConsumer, pose, 0.5F, -0.5F, 0F, 1F, 1F, 0xFFFFFF, 0.5F);
            vertex(vertexConsumer, pose, 0.5F, 0.5F, 0F, 1F, 0F, 0xFFFFFF, 0.5F);
            vertex(vertexConsumer, pose, -0.5F, 0.5F, 0F, 0F, 0F, 0xFFFFFF, 0.5F);
        });

        stack.pushPose();
        stack.translate(0D, 1D, 0D);
        stack.mulPose(Axis.XP.rotationDegrees(180F));

        int textWidth = font.width(waypoint.getName());

        float offsetX = (float) (-textWidth / 2);
        float offsetY = (float) (-font.lineHeight / 2);

        float textScale = 0.05F;

        stack.scale(textScale, textScale, textScale);

        if (isLookingAtWaypoint(mainCamera, waypointPos)) {
            MutableComponent name;
            if (CoordinateHUD.CLIENT_CONFIG.showWaypointDistance.get()) {
                name = Component.translatable("message.coordinatehud.waypoint_name_distance", waypoint.getName(), (int) mainCamera.position().distanceTo(Vec3.atCenterOf(waypoint.getPos())));
            } else {
                name = Component.translatable("message.coordinatehud.waypoint_name", waypoint.getName());
            }
            name.withStyle(ChatFormatting.WHITE);

            collector.submitText(stack, offsetX, offsetY, name.getVisualOrderText(), false, Font.DisplayMode.SEE_THROUGH, LightCoordsUtil.FULL_BRIGHT, 0xFFFFFFFF, 0x00000000, 0x00000000);
            collector.submitText(stack, offsetX, offsetY, name.getVisualOrderText(), false, Font.DisplayMode.NORMAL, LightCoordsUtil.FULL_BRIGHT, 0xFFFFFFFF, 0x00000000, 0x00000000);
        }

        stack.popPose();
        stack.popPose();
    }

    private static Vec3 getFakePos(Camera camera, Vec3 pos) {
        Integer waypointDistance = CoordinateHUD.CLIENT_CONFIG.waypointScaleDistance.get();
        Vec3 cameraPos = camera.position();

        if (cameraPos.distanceTo(pos) < waypointDistance) {
            return pos;
        }

        Vec3 dir = pos.subtract(cameraPos).normalize();
        return cameraPos.add(dir.scale(waypointDistance));
    }

    private static boolean isLookingAtWaypoint(Camera camera, Vec3 waypointPos) {
        Integer waypointDistance = CoordinateHUD.CLIENT_CONFIG.waypointScaleDistance.get();
        Vec3 cameraPos = camera.position();
        Vec3 dir = new Vec3(camera.forwardVector().x(), camera.forwardVector().y(), camera.forwardVector().z());
        Vec3 waypointDir = waypointPos.subtract(cameraPos).normalize();
        double threshold = 0.999D;
        double distance = cameraPos.distanceTo(waypointPos);
        if (distance < waypointDistance) {
            threshold = Mth.lerp(1 - distance / waypointDistance, 0.999D, 0.99D);
        }
        return dir.dot(waypointDir) > threshold;
    }

    private static void vertex(VertexConsumer builder, PoseStack.Pose pose, float x, float y, float z, float u, float v, int color, int alpha) {
        vertex(builder, pose, x, y, z, u, v, (color & 0xFFFFFF) | alpha << 24);
    }

    private static void vertex(VertexConsumer builder, PoseStack.Pose pose, float x, float y, float z, float u, float v, int color, float alpha) {
        vertex(builder, pose, x, y, z, u, v, color, (int) (alpha * 255F));
    }

    private static void vertex(VertexConsumer builder, PoseStack.Pose pose, float x, float y, float z, float u, float v, int color) {
        builder.addVertex(pose, x, y, z)
                .setColor(color)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightCoordsUtil.FULL_BRIGHT)
                .setNormal(0F, 0F, -1F);
    }

}
