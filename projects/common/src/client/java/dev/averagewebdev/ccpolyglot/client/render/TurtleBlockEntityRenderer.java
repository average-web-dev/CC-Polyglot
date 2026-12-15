// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.math.Transformation;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.client.platform.ClientPlatformHelper;
import dev.averagewebdev.ccpolyglot.client.turtle.HandModels;
import dev.averagewebdev.ccpolyglot.client.turtle.ModuleIcons;
import dev.averagewebdev.ccpolyglot.client.turtle.look.TurtleLook;
import dev.averagewebdev.ccpolyglot.client.turtle.look.TurtleLooks;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.util.Holiday;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.CommonColors;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

public class TurtleBlockEntityRenderer implements BlockEntityRenderer<TurtleBlockEntity> {
    public static final ResourceLocation COLOUR_TURTLE_MODEL = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_colour");

    /** How far away, in blocks, module icons and an item on the back are drawn. */
    private static final double DETAIL_DISTANCE = 32;

    private final BlockEntityRenderDispatcher renderer;
    private final Font font;

    public TurtleBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        renderer = context.getBlockEntityRenderDispatcher();
        font = context.getFont();
    }

    @Override
    public void render(TurtleBlockEntity turtle, float partialTicks, PoseStack transform, MultiBufferSource buffers, int lightmapCoord, int overlayLight) {
        transform.pushPose();

        // Translate the turtle first, so the label moves with it.
        var offset = turtle.getRenderOffset(partialTicks);
        transform.translate(offset.x, offset.y, offset.z);

        // Render the label
        var label = turtle.getLabel();
        var hit = renderer.cameraHitResult;
        if (label != null && hit != null && hit.getType() == HitResult.Type.BLOCK && turtle.getBlockPos().equals(((BlockHitResult) hit).getBlockPos())) {
            var mc = Minecraft.getInstance();
            var font = this.font;

            transform.pushPose();
            transform.translate(0.5, 1.2, 0.5);
            transform.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            transform.scale(0.025f, -0.025f, 0.025f);

            var matrix = transform.last().pose();
            var opacity = (int) (mc.options.getBackgroundOpacity(0.25f) * 255) << 24;
            var width = -font.width(label) / 2.0f;
            font.drawInBatch(label, width, 0, 0x20ffffff, false, matrix, buffers, Font.DisplayMode.SEE_THROUGH, opacity, lightmapCoord);
            font.drawInBatch(label, width, 0, CommonColors.WHITE, false, matrix, buffers, Font.DisplayMode.NORMAL, 0, lightmapCoord);

            transform.popPose();
        }

        // Then apply rotation and flip if needed.
        transform.translate(0.5f, 0.5f, 0.5f);
        var yaw = turtle.getRenderYaw(partialTicks);
        transform.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));
        if (label != null && (label.equals("Dinnerbone") || label.equals("Grumm"))) {
            transform.scale(1.0f, -1.0f, 1.0f);
        }
        transform.translate(-0.5f, -0.5f, -0.5f);

        // Render the turtle: as a module with a body look shows it (#97 P6), else its own body.
        var bodyModule = bodyModule(turtle);
        if (bodyModule != null) {
            renderBodyLook(transform, buffers, lightmapCoord, overlayLight, turtle, bodyModule);
        } else {
            var colour = turtle.getColour();
            var overlay = turtle.getOverlay();

            if (colour == -1) {
                // Render the turtle using its item model.
                var modelManager = Minecraft.getInstance().getItemRenderer().getItemModelShaper();
                var model = modelManager.getItemModel(turtle.getBlockState().getBlock().asItem());
                if (model == null) model = modelManager.getModelManager().getMissingModel();
                renderModel(transform, buffers, lightmapCoord, overlayLight, model, null);
            } else {
                // Otherwise render it using the colour item.
                renderModel(transform, buffers, lightmapCoord, overlayLight, COLOUR_TURTLE_MODEL, new int[]{ FastColor.ARGB32.opaque(colour) });
            }

            // Render the overlay
            if (overlay != null) renderModel(transform, buffers, lightmapCoord, overlayLight, overlay.model(), null);

            // And the Christmas overlay.
            var showChristmas = TurtleOverlay.showElfOverlay(overlay, Holiday.getCurrent() == Holiday.CHRISTMAS);
            if (showChristmas) renderModel(transform, buffers, lightmapCoord, overlayLight, TurtleOverlay.ELF_MODEL, null);
        }

        renderHand(transform, buffers, lightmapCoord, overlayLight, turtle, TurtleSide.LEFT, partialTicks);
        renderHand(transform, buffers, lightmapCoord, overlayLight, turtle, TurtleSide.RIGHT, partialTicks);

        // Module icons and the back item are a few pixels each: further away they are not worth an item render each.
        var camera = renderer.camera;
        var near = camera != null && camera.getPosition().distanceToSqr(turtle.getBlockPos().getCenter()) <= DETAIL_DISTANCE * DETAIL_DISTANCE;
        renderModules(transform, buffers, lightmapCoord, overlayLight, turtle, near);
        renderBack(transform, buffers, lightmapCoord, overlayLight, turtle, near);

        transform.popPose();
    }

    /** The module slots as buttons on the head, each module's icon on its button (#97 P6). */
    private void renderModules(PoseStack transform, MultiBufferSource buffers, int lightmapCoord, int overlayLight, TurtleBlockEntity turtle, boolean showIcons) {
        var cells = ModuleIcons.layout(turtle.getModuleSlots());
        if (cells.isEmpty()) return;

        var modelManager = Minecraft.getInstance().getItemRenderer().getItemModelShaper().getModelManager();
        var button = ClientPlatformHelper.get().getModel(modelManager, ModuleIcons.BUTTON_MODEL);

        for (var cell : cells) {
            transform.pushPose();
            transform.mulPose(cell.buttonTransform());
            renderModel(transform, buffers, lightmapCoord, overlayLight, button, null);
            transform.popPose();

            var item = turtle.getModuleItem(cell.slot());
            if (!showIcons || item.isEmpty()) continue;
            transform.pushPose();
            transform.mulPose(cell.iconTransform());
            Minecraft.getInstance().getItemRenderer().renderStatic(
                item, ItemDisplayContext.GUI, lightmapCoord, overlayLight, transform, buffers, turtle.getLevel(), 0
            );
            transform.popPose();
        }
    }

    /** The item of the first module, by slot, whose look has a {@linkplain TurtleLook.Body body}, if any. */
    private static @Nullable ItemStack bodyModule(TurtleBlockEntity turtle) {
        for (var slot = 0; slot < turtle.getModuleSlots(); slot++) {
            var item = turtle.getModuleItem(slot);
            if (!item.isEmpty() && TurtleLooks.of(item).body().isPresent()) return item;
        }
        return null;
    }

    /**
     * A module that changes the turtle's whole look (#97 P6): its look's model around the body, and the item itself
     * inside, filling the body, through the item renderer so its own renderer and animations run.
     */
    private void renderBodyLook(PoseStack transform, MultiBufferSource buffers, int lightmapCoord, int overlayLight, TurtleBlockEntity turtle, ItemStack item) {
        var body = TurtleLooks.of(item).body().orElseThrow();
        renderModel(transform, buffers, lightmapCoord, overlayLight, body.model(), null);
        if (body.inner() != TurtleLook.Inner.ITEM) return;

        transform.pushPose();
        transform.mulPose(ModuleIcons.bodyTransform());
        transform.translate(0.5f, 0.5f, 0.5f);
        Minecraft.getInstance().getItemRenderer().renderStatic(
            item, ItemDisplayContext.NONE, lightmapCoord, overlayLight, transform, buffers, turtle.getLevel(), 0
        );
        transform.popPose();
    }

    /** The module worn on the back (#97 P6): its look's back model, else the item as an item frame shows it. */
    private void renderBack(PoseStack transform, MultiBufferSource buffers, int lightmapCoord, int overlayLight, TurtleBlockEntity turtle, boolean near) {
        var item = turtle.getBackModuleItem();
        if (item.isEmpty()) return;

        var look = TurtleLooks.of(item).back();
        if (look.isPresent()) {
            renderModel(transform, buffers, lightmapCoord, overlayLight, look.get(), null);
        } else if (near) {
            transform.pushPose();
            transform.mulPose(ModuleIcons.backTransform());
            Minecraft.getInstance().getItemRenderer().renderStatic(
                item, ItemDisplayContext.FIXED, lightmapCoord, overlayLight, transform, buffers, turtle.getLevel(), 0
            );
            transform.popPose();
        }
    }

    private void renderHand(PoseStack transform, MultiBufferSource buffers, int lightmapCoord, int overlayLight, TurtleBlockEntity turtle, TurtleSide side, float f) {
        var item = turtle.getHandItem(side);
        if (item.isEmpty()) return;
        transform.pushPose();

        var toolAngle = turtle.getToolRenderAngle(side, f);
        transform.translate(0.0f, 0.5f, 0.5f);
        transform.mulPose(Axis.XN.rotationDegrees(toolAngle));
        transform.translate(0.0f, -0.5f, -0.5f);

        var look = TurtleLooks.of(item).hand();
        if (look.isPresent()) {
            renderModel(transform, buffers, lightmapCoord, overlayLight, look.get().model(side), null);
        } else {
            // Through the item renderer, so an item drawn by its own renderer (a chest, a shield), animated textures and
            // the glint show as they do elsewhere. The item renderer centres the model itself.
            applyTransformation(transform, HandModels.placement(item, side));
            transform.translate(0.5f, 0.5f, 0.5f);
            var context = HandModels.displayContext(item);
            if (context == ItemDisplayContext.FIXED) transform.mulPose(HandModels.FRAME_TURN);
            Minecraft.getInstance().getItemRenderer().renderStatic(
                item, context, lightmapCoord, overlayLight, transform, buffers, turtle.getLevel(), 0
            );
        }

        transform.popPose();
    }

    private void renderModel(PoseStack transform, MultiBufferSource buffers, int lightmapCoord, int overlayLight, ResourceLocation modelLocation, int @Nullable [] tints) {
        var modelManager = Minecraft.getInstance().getItemRenderer().getItemModelShaper().getModelManager();
        renderModel(transform, buffers, lightmapCoord, overlayLight, ClientPlatformHelper.get().getModel(modelManager, modelLocation), tints);
    }

    /**
     * Render a block model.
     *
     * @param transform     The current matrix stack.
     * @param renderer      The buffer to write to.
     * @param lightmapCoord The current lightmap coordinate.
     * @param overlayLight  The overlay light.
     * @param model         The model to render.
     * @param tints         Tints for the quads, as an array of RGB values.
     * @see net.minecraft.client.renderer.block.ModelBlockRenderer#renderModel
     */
    private void renderModel(PoseStack transform, MultiBufferSource renderer, int lightmapCoord, int overlayLight, BakedModel model, int @Nullable [] tints) {
        ClientPlatformHelper.get().renderBakedModel(transform, renderer, model, lightmapCoord, overlayLight, tints);
    }

    private static void applyTransformation(PoseStack stack, Transformation transformation) {
        var trans = transformation.getTranslation();
        stack.translate(trans.x(), trans.y(), trans.z());

        stack.mulPose(transformation.getLeftRotation());

        var scale = transformation.getScale();
        stack.scale(scale.x(), scale.y(), scale.z());

        stack.mulPose(transformation.getRightRotation());
    }
}
