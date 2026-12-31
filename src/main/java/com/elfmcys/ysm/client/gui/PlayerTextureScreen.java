package com.elfmcys.ysm.client.gui;

import net.minecraft.client.input.MouseButtonEvent;
import com.elfmcys.ysm.model.catalog.client.entry.CatalogModelMetadata;
import com.elfmcys.ysm.model.catalog.client.entry.ClientCatalogEntry;
import com.elfmcys.ysm.model.selection.SelectionTarget;
import com.elfmcys.ysm.client.gui.button.CatalogCardPointer;
import com.elfmcys.ysm.client.animation.AnimationRegister;
import com.elfmcys.ysm.client.event.RegisterEntityRenderersEvent;
import com.elfmcys.ysm.client.gui.button.CatalogTextureButton;
import com.elfmcys.ysm.model.resource.client.ModelRenderTarget;
import com.elfmcys.ysm.model.resource.client.ModelResourcePurpose;
import com.elfmcys.ysm.model.resource.client.ResourceLease;
import com.elfmcys.ysm.model.resource.client.ResourceRequest;
import com.elfmcys.ysm.client.demand.ClientDemandCoordinator;
import com.elfmcys.ysm.client.demand.ModelResourceDemand;
import com.elfmcys.ysm.model.service.ClientModelService;
import com.elfmcys.ysm.model.domain.ModelFileIdentity;
import com.elfmcys.ysm.model.domain.PublishedModelId;
import com.elfmcys.ysm.model.session.client.ClientCatalogSnapshot;
import com.elfmcys.ysm.util.RenderUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Texture/animation picker for one model: plain labelled buttons around a draggable 3D preview. */
public class PlayerTextureScreen extends ModelScreen {
    private static final String ANIMATION_ANNOTATIONS = "——";
    private static final float SCALE_MAX = 360f;
    private static final float SCALE_MIN = 18f;
    private static final float PITCH_MAX = 90f;
    private static final float PITCH_MIN = -90f;
    private static final int LEFT_MOUSE_BUTTON = 0;
    private static final int RIGHT_MOUSE_BUTTON = 1;
    private static final int TEXTURES_PER_PAGE = 4;

    protected @Nullable CustomGuiPlayerEntity previewEntity;
    private final PublishedModelId identity;
    private final PlayerModelScreen parent;
    private final List<String> animations = new ArrayList<>();
    private final CatalogCardPointer pointer = new CatalogCardPointer();
    private List<CatalogTextureButton> textureButtons = List.of();
    private @Nullable ModelRenderTarget animationSource;
    private @Nullable ClientDemandCoordinator.PageScope pageScope;
    private @Nullable TexturePreviewBatch texturePreviews;
    private @Nullable TextureCatalog previewCatalog;
    private @Nullable String selectedAnimation;
    private @Nullable Button stopAnimation;
    private boolean previewHovered;
    private int maxTexturePage;
    private int texturePage;
    private int maxAnimationPage;
    private int animationPage;
    protected int x;
    protected int y;
    protected float posX;
    protected float posY = -60;
    protected float scale = 80;
    protected float yaw = 165;
    protected float pitch = -5;
    protected boolean showGround = true;

    public PlayerTextureScreen(PlayerModelScreen parent, ModelRenderTarget model) {
        super(Component.literal("Player Texture GUI"), parent);
        this.parent = parent;
        identity = model.publishedId();
    }

    boolean receiveReady(ResourceRequest request, ResourceLease lease) {
        CustomGuiPlayerEntity preview = null;
        try {
            if (!hasCurrentWorld() || previewEntity != null || request.purpose() != ModelResourcePurpose.FULL
                || lease.purpose() != ModelResourcePurpose.FULL || !lease.isCurrent(request))
                return false;
            preview = new CustomGuiPlayerEntity(ModelResourcePurpose.FULL);
            var receiving = lease;
            lease = null;
            if (preview.receiveReady(request, receiving) != ClientDemandCoordinator.InstallationResult.INSTALLED)
                return false;
            preview.getPreviewInfo().setPreview(AnimationRegister.IDLE);
            previewEntity = preview;
            preview = null;
            return true;
        } finally {
            if (lease != null)
                lease.close();
            if (preview != null)
                preview.retire();
        }
    }

    @Override
    protected void init() {
        var service = ClientModelService.instance();
        var demands = service.demands();
        if (!hasCurrentWorld() || previewEntity == null || demands == null)
            return;
        var previousFocus = getFocused();
        clearWidgets();
        var catalog = service.catalog();
        var entry = catalog.find(identity).orElse(null);
        var content = textureCatalog(catalog, entry);
        var previews = texturePreviews;
        if (previews == null || !content.equals(previewCatalog)) {
            var buttons = createTextureButtons(entry);
            previews = new TexturePreviewBatch(service, buttons, content.permitsContent());
            textureButtons = buttons;
            texturePreviews = previews;
            previewCatalog = content;
            maxTexturePage = Math.max(0, (buttons.size() - 1) / TEXTURES_PER_PAGE);
            texturePage = Math.min(texturePage, maxTexturePage);
        }
        var signature = new TexturePage(content, texturePage);
        if (pageScope == null || !pageScope.matches(signature))
            replaceTexturePage(demands, signature, previews);
        x = (width - 420) / 2;
        y = (height - 235) / 2;
        maxAnimationPage = Math.max(0, (animations.size() - 1) / 11);
        animationPage = Math.min(animationPage, maxAnimationPage);

        addPanelControls();
        addAnimationButtons();
        addTexturePageButtons();
        var visible = visibleTextureButtons();
        for (int slot = 0; slot < visible.size(); slot++) {
            var button = visible.get(slot);
            button.setX(x + 306 + 56 * (slot % 2));
            button.setY(y + 5 + 104 * (slot / 2));
            addRenderableWidget(button);
        }
        if (previousFocus != null && visible.contains(previousFocus))
            setFocused(previousFocus);
    }

    /** Return sits in the left panel header; preview controls overlay the top of the 3D view. */
    private void addPanelControls() {
        addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.model.return"),
            button -> showScreen(parent)).bounds(x + 5, y + 1, 80, 20).build());

        stopAnimation = Button.builder(Component.translatable("gui.yes_steve_model.model.stop"),
            button -> selectPreviewAnimation(null)).bounds(x + 95, y + 2, 64, 20)
            .tooltip(Tooltip.create(Component.translatable("gui.yes_steve_model.model.stop"))).build();
        stopAnimation.active = animationSource != null;
        addRenderableWidget(stopAnimation);
        addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.model.reset"), button -> {
            posX = 0;
            posY = -60;
            scale = 80;
            yaw = 165;
            pitch = -5;
        }).bounds(x + 163, y + 2, 62, 20).tooltip(Tooltip.create(Component.translatable("gui.yes_steve_model.model.reset")))
            .build());
        addRenderableWidget(new GroundButton(x + 229, y + 2, 68, 20));
    }

    /** Toggle whose label shows the current ground state. */
    private final class GroundButton extends Button {
        GroundButton(int x, int y, int width, int height) {
            super(x, y, width, height, Component.empty(), button -> showGround = !showGround, DEFAULT_NARRATION);
            setTooltip(Tooltip.create(Component.translatable("gui.yes_steve_model.model.ground")));
        }

        @Override
        public Component getMessage() {
            return Component.translatable(showGround ? "gui.yes_steve_model.model.ground_on"
                : "gui.yes_steve_model.model.ground_off");
        }

        @Override
        public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            extractDefaultSprite(graphics);
            extractDefaultLabel(graphics.textRenderer());
        }
    }

    private void replaceTexturePage(ClientDemandCoordinator demands, TexturePage signature,
        TexturePreviewBatch previews) {
        var previous = pageScope;
        pageScope = null;
        var current = demands.replacePage(previous, signature);
        pageScope = current;
        current.action(new ClientDemandCoordinator.PageAction() {
            @Override
            public void advance(ModelResourceDemand.Mode mode) {}

            @Override
            public void close() {
                try {
                    // Only the acquisition belongs to a single pagination scope.
                    if (pageScope != current && texturePreviews == previews)
                        previews.cancelPending();
                    else
                        previews.close();
                } finally {
                    if (pageScope == current)
                        releaseResources();
                }
            }
        });
    }

    private void addAnimationButtons() {
        for (var slot = 0; slot < 11; slot++) {
            var index = slot + animationPage * 11;
            if (index >= animations.size()) {
                break;
            }
            var name = animations.get(index);
            var key = "gui.yes_steve_model.texture.button.%s".formatted(name.replace(':', '.'));
            var keyDesc = key + ".desc";
            var label = I18n.exists(key) ? Component.translatable(key) : Component.literal(name);
            var button =
                Button.builder(label, button2 -> selectPreviewAnimation(name)).bounds(x + 5, y + 27 + 17 * slot, 80, 16)
                    .build();
            if (I18n.exists(keyDesc)) {
                button.setTooltip(Tooltip
                    .create(Component.translatable(keyDesc).withStyle(ChatFormatting.GOLD)
                        .append(Component.literal("\n"))
                        .append(Component.translatable("gui.yes_steve_model.texture.button.animation_name", name)
                            .withStyle(ChatFormatting.GRAY))));
            }
            addRenderableWidget(button);
        }
        // Animation page navigation at the bottom of the left panel.
        var previous = Button.builder(Component.literal("<"), button -> {
            if (animationPage > 0) {
                animationPage--;
                init();
            }
        }).bounds(x + 5, y + 214, 26, 18).build();
        previous.active = animationPage > 0;
        addRenderableWidget(previous);
        var next = Button.builder(Component.literal(">"), button -> {
            if (animationPage < maxAnimationPage) {
                animationPage++;
                init();
            }
        }).bounds(x + 59, y + 214, 26, 18).build();
        next.active = animationPage < maxAnimationPage;
        addRenderableWidget(next);
    }

    private void addTexturePageButtons() {
        var previous = Button.builder(Component.literal("<"), button -> {
            if (texturePage > 0) {
                texturePage--;
                init();
            }
        }).bounds(x + 304, y + 213, 24, 18).build();
        previous.active = texturePage > 0;
        addRenderableWidget(previous);
        var next = Button.builder(Component.literal(">"), button -> {
            if (texturePage < maxTexturePage) {
                texturePage++;
                init();
            }
        }).bounds(x + 394, y + 213, 24, 18).build();
        next.active = texturePage < maxTexturePage;
        addRenderableWidget(next);
    }

    private List<CatalogTextureButton> createTextureButtons(@Nullable ClientCatalogEntry entry) {
        // The intrinsic model's selection has no texture variant.
        if (entry == null || identity.isIntrinsicDefault())
            return List.of();
        var metadata = CatalogModelMetadata.from(entry);
        var view = metadata.representation().view();
        var textures = view.getPlayer().getTextureNames().stream().sorted().toList();
        var locale = minecraft.getLanguageManager().getSelected();
        var buttons = new ArrayList<CatalogTextureButton>(textures.size());
        for (var texture : textures) {
            var key = "files.player.texture." + texture;
            var label = Component.literal(metadata.localized(locale, key, texture));
            buttons.add(
                new CatalogTextureButton(new SelectionTarget(entry.modelHash(), texture), label, this::selectTexture));
        }
        return buttons;
    }

    private List<CatalogTextureButton> visibleTextureButtons() {
        int first = Math.min(texturePage * TEXTURES_PER_PAGE, textureButtons.size());
        return textureButtons.subList(first, Math.min(first + TEXTURES_PER_PAGE, textureButtons.size()));
    }

    protected void selectTexture(SelectionTarget target) {
        if (!hasCurrentWorld() || previewEntity == null)
            return;
        if (!parent.permitsTextureTarget(target))
            return;
        previewEntity.setResourceDemandMode(ModelResourceDemand.Mode.ONLINE);
        previewEntity.updatePublishedModelAndTexture(target.identity(), target.texture());
        parent.selectTexture(target);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (!hasCurrentWorld() || previewEntity == null)
            return;
        updatePointer(mouseX, mouseY);
        var page = pageScope;
        var previews = texturePreviews;
        if (page == null || previews == null || page.isClosed())
            return;
        var catalog = ClientModelService.instance().catalog();
        if (!page.matches(pageIdentity(catalog)))
            return;
        var visible = visibleTextureButtons();
        if (previews.hasWork(visible)) {
            try (var frame = page.beginFrame()) {
                previews.advance(page, visible, graphics);
            }
            if (page != pageScope || page.isClosed() || !hasCurrentWorld())
                return;
        }
        RenderUtil.fillGradient(graphics, x, y, x + 90, y + 235, 0xFF222222, 0xFF222222);
        RenderUtil.fillGradient(graphics, x + 93, y, x + 299, y + 235, 0xFF222222, 0xFF222222);
        RenderUtil.fillGradient(graphics, x + 302, y, x + 420, y + 235, 0xFF222222, 0xFF222222);

        previewEntity.getPreviewInfo()
            .setPreview(selectedAnimation == null ? AnimationRegister.IDLE : selectedAnimation);
        renderReferenceEntity(graphics, partialTick);

        var font = minecraft.font;
        var texturePageInfo = "%d/%d".formatted(texturePage + 1, maxTexturePage + 1);
        graphics.text(font, texturePageInfo, x + 302 + (118 - font.width(texturePageInfo)) / 2,
            y + 223 - font.lineHeight / 2, 0xFFF3EFE0);
        var animationPageInfo = "%d/%d".formatted(animationPage + 1, maxAnimationPage + 1);
        graphics.text(font, animationPageInfo, x + 5 + (80 - font.width(animationPageInfo)) / 2, y + 218, 0xFFF3EFE0);
        if (animationSource == null) {
            var failed = previewEntity.modelLoadFailure() != null;
            RenderUtil.drawCenteredString(graphics, font,
                Component.translatable(failed ? "gui.yes_steve_model.texture.animation_failed"
                    : "gui.yes_steve_model.texture.animation_loading"),
                x + 45, y + 110, failed ? 0xFFFF5555 : 0xFFF3EFE0);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void tick() {
        if (!hasCurrentWorld() || previewEntity == null)
            return;
        var catalog = ClientModelService.instance().catalog();
        if (pageScope == null || !pageScope.matches(pageIdentity(catalog)))
            init();
        refreshAnimationList();
    }

    private TexturePage pageIdentity(ClientCatalogSnapshot catalog) {
        return new TexturePage(textureCatalog(catalog, catalog.find(identity).orElse(null)), texturePage);
    }

    private TextureCatalog textureCatalog(ClientCatalogSnapshot catalog, @Nullable ClientCatalogEntry entry) {
        var representation = entry == null ? null : entry.displayRepresentation().identity();
        return new TextureCatalog(representation, catalog.permitsRuntimeContent(identity));
    }

    private void refreshAnimationList() {
        var ready = previewEntity.displayedModel();
        if (ready == null || ready == animationSource)
            return;
        animationSource = ready;
        var next = ready.playerResources().animations().keySet().stream()
            .filter(name -> !name.startsWith(ANIMATION_ANNOTATIONS)).sorted().toList();
        if (selectedAnimation != null && !next.contains(selectedAnimation)) {
            selectPreviewAnimation(null);
        }
        if (!animations.equals(next)) {
            animations.clear();
            animations.addAll(next);
            init();
        }
    }

    protected void renderReferenceEntity(GuiGraphicsExtractor graphics, float partialTick) {
        RenderUtil.pushScissor(graphics, x + 93, y, x + 299, y + 235);
        RenderUtil.renderTextureScreenEntity(graphics,
            new net.minecraft.client.gui.navigation.ScreenRectangle(x + 93, y, 206, 235), scale, pitch, yaw, posX, posY,
            partialTick, previewEntity, RegisterEntityRenderersEvent.getPlayerRenderer(), showGround);
        RenderUtil.popScissor(graphics);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        pointer.mouseMoved();
        super.mouseMoved(mouseX, mouseY);
        updatePointer(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        pointer.mouseMoved();
        updatePointer(mouseX, mouseY);
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        pointer.keyPressed();
        var handled = super.keyPressed(event);
        previewHovered = false;
        updatePreviewSoundInteraction();
        return handled;
    }

    @Override
    public void resize(int width, int height) {
        var focused = getFocused();
        super.resize(width, height);
        if (focused != null && visibleTextureButtons().contains(focused))
            setFocused(focused);
    }

    private void updatePointer(double mouseX, double mouseY) {
        var keyboard = minecraft.getLastInputType().isKeyboard();
        previewHovered = !pointer.usesKeyboard(keyboard) && inViewRange(mouseX, mouseY)
            && (stopAnimation == null || !stopAnimation.isMouseOver(mouseX, mouseY));
        updatePreviewSoundInteraction();
    }

    private void selectPreviewAnimation(@Nullable String animation) {
        selectedAnimation = animation;
        updatePreviewSoundInteraction();
    }

    private void updatePreviewSoundInteraction() {
        if (previewEntity != null)
            previewEntity.setSoundInteraction(selectedAnimation != null || previewHovered);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (!inViewRange(mouseX, mouseY)) {
            return false;
        }
        if (button == LEFT_MOUSE_BUTTON) {
            yaw += (float)(1.5 * dragX);
            pitch = Mth.clamp(pitch - (float)dragY, PITCH_MIN, PITCH_MAX);
        } else if (button == RIGHT_MOUSE_BUTTON) {
            posX += (float)dragX;
            posY += (float)dragY;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double delta = scrollY;
        pointer.mouseMoved();
        updatePointer(mouseX, mouseY);
        if (delta == 0) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        if (inViewRange(mouseX, mouseY)) {
            scale = Mth.clamp(scale + (float)delta * 0.07f * scale, SCALE_MIN, SCALE_MAX);
            return true;
        }
        if (inAnimationRange(mouseX, mouseY)) {
            var next = page(animationPage, maxAnimationPage, delta);
            if (next != animationPage) {
                animationPage = next;
                init();
            }
            return true;
        }
        if (inTextureRange(mouseX, mouseY)) {
            var next = page(texturePage, maxTexturePage, delta);
            if (next != texturePage) {
                texturePage = next;
                init();
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void removed() {
        releaseResources();
        super.removed();
    }

    void releaseResources() {
        var scope = pageScope;
        var preview = previewEntity;
        previewEntity = null;
        try {
            closePage();
        } finally {
            if (preview != null) {
                if (scope == null)
                    preview.retire();
                else
                    scope.afterFrame(preview::retire);
            }
            animationSource = null;
            animations.clear();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void closePage() {
        var scope = pageScope;
        texturePreviews = null;
        previewCatalog = null;
        pageScope = null;
        textureButtons = List.of();
        if (scope != null)
            scope.close();
    }

    private int page(int current, int maximum, double delta) {
        var next = delta > 0 ? Math.max(0, current - 1) : Math.min(maximum, current + 1);
        if (next != current) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
        }
        return next;
    }

    private boolean inViewRange(double mouseX, double mouseY) {
        return mouseX > x + 93 && mouseX < x + 299 && mouseY > y && mouseY < y + 235;
    }

    private boolean inAnimationRange(double mouseX, double mouseY) {
        return mouseX > x && mouseX < x + 90 && mouseY > y + 22 && mouseY < y + 235;
    }

    private boolean inTextureRange(double mouseX, double mouseY) {
        return mouseX > x + 302 && mouseX < x + 420 && mouseY > y && mouseY < y + 235;
    }

    private record TextureCatalog(@Nullable ModelFileIdentity representation, boolean permitsContent) {
    }

    private record TexturePage(TextureCatalog catalog, int index) {
    }
}
