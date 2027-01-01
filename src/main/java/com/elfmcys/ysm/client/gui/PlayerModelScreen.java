package com.elfmcys.ysm.client.gui;

import com.elfmcys.ysm.capability.fabric.EntityCapabilityHolder;
import net.minecraft.client.input.CharacterEvent;
import com.elfmcys.ysm.model.selection.SelectionTarget;
import com.elfmcys.ysm.client.gui.button.CatalogCardPointer;
import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.util.RenderUtil;
import com.elfmcys.ysm.capability.AuthModelsCapabilityProvider;
import com.elfmcys.ysm.capability.PlayerAnimatableCapabilityProvider;
import com.elfmcys.ysm.client.event.DownloadScreenInterModEvent;
import com.elfmcys.ysm.client.gui.button.CatalogModelButton;
import com.elfmcys.ysm.client.gui.button.FailedCatalogModelButton;
import com.elfmcys.ysm.client.gui.button.FavouriteButton;
import com.elfmcys.ysm.client.gui.button.PackButton;
import com.elfmcys.ysm.client.input.PlayerModelScreenKey;
import com.elfmcys.ysm.model.session.client.ClientCatalogSnapshot;
import com.elfmcys.ysm.model.domain.ModelId;
import com.elfmcys.ysm.model.domain.ModelPackDescriptor;
import com.elfmcys.ysm.model.resource.client.ModelRenderTarget;
import com.elfmcys.ysm.model.resource.client.ModelResourcePurpose;
import com.elfmcys.ysm.model.resource.client.ResourceRequest;
import com.elfmcys.ysm.model.resource.client.ResourceLease;
import com.elfmcys.ysm.model.resource.client.AcquireResult;
import com.elfmcys.ysm.model.resource.client.asset.PageImages;
import com.elfmcys.ysm.client.demand.ClientDemandCoordinator;
import com.elfmcys.ysm.model.service.ClientModelService;
import com.elfmcys.ysm.util.ModelIdUtil;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.glfw.GLFW;
import org.jetbrains.annotations.Nullable;

/**
 * Main model browser: left panel previews the current player model, right panel shows the catalog grid.
 * All actions are plain labelled vanilla buttons so every control is self-explanatory.
 */
public class PlayerModelScreen extends ModelScreen {
    private static final int PANEL_WIDTH = 420;
    private static final int PANEL_HEIGHT = 235;

    private final ClientModelService service = ClientModelService.instance();
    private final CatalogBrowserState browser = new CatalogBrowserState();
    private final CatalogCardPointer pointer = new CatalogCardPointer();
    private final List<CatalogModelButton> modelButtons = new ArrayList<>();
    private final List<FailedCatalogModelButton> failedButtons = new ArrayList<>();
    private final List<PackButton> packButtons = new ArrayList<>();
    private final Map<String, ModelPackDescriptor> packDescriptors = new LinkedHashMap<>();
    private ClientDemandCoordinator.PageScope pageScope;
    private com.elfmcys.ysm.client.gui.button.CatalogPageFrame pageFrame;
    private final List<AbstractWidget> pageWidgets = new ArrayList<>();
    private Button textureButton;
    private EditBox textField;
    protected int x;
    protected int y;

    public PlayerModelScreen() {
        super(Component.literal("YSM Player Model GUI"));
        rebuildCatalog(service.catalog());
    }

    protected PlayerTextureScreen getTextureScreen(ModelRenderTarget renderTarget) {
        return new PlayerTextureScreen(this, renderTarget);
    }

    protected ModelInfoScreen getModelInfoScreen(PlayerModelScreen parent, ModelRenderTarget model) {
        return new ModelInfoScreen(parent, model);
    }

    private void selectModel(ModelId hash, String defaultTexture) {
        if (!hasCurrentWorld())
            return;
        var owner = service.selection();
        if (owner != null)
            owner.selectModel(hash, defaultTexture);
    }

    protected void selectTexture(SelectionTarget target) {
        if (!hasCurrentWorld())
            return;
        var owner = service.selection();
        if (owner != null)
            owner.select(target);
    }

    protected @Nullable SelectionTarget currentTextureTarget() {
        var owner = service.selection();
        return owner == null ? null : owner.authority();
    }

    protected boolean canOpenTexturePage() {
        return hasCurrentWorld();
    }

    protected boolean permitsTextureTarget(SelectionTarget target) {
        return true;
    }

    protected ResourceRequest textureRequest(SelectionTarget target) {
        return service.resourceRequest(target.identity(), "player", target.texture(), ModelResourcePurpose.FULL, null);
    }

    protected @Nullable ResourceLease findTextureReady(ResourceRequest request) {
        return service.findReady(request).orElse(null);
    }

    protected boolean permitsTextureRequest(ResourceRequest request) {
        return service.permitsAcquisition(request);
    }

    protected final void openTexturePage(SelectionTarget target) {
        if (!canOpenTexturePage() || !permitsTextureTarget(target))
            return;
        ResourceLease lease = null;
        PlayerTextureScreen next = null;
        try {
            var request = textureRequest(target);
            if (request.purpose() != ModelResourcePurpose.FULL || !permitsTextureRequest(request))
                return;
            lease = findTextureReady(request);
            if (lease == null || lease.purpose() != ModelResourcePurpose.FULL || !lease.isCurrent(request)
                || !(lease.poll() instanceof AcquireResult.Ready ready))
                return;
            next = getTextureScreen(ready.target());
            if (next == null || !canOpenTexturePage())
                return;
            var received = lease;
            lease = null;
            if (!next.receiveReady(request, received))
                return;
            if (!canOpenTexturePage() || !permitsTextureTarget(target) || !received.isCurrent(request))
                return;
            if (showTextureScreen(next)) {
                next = null;
                received.recordDelivery();
            }
        } catch (RuntimeException failure) {
            YesSteveModel.LOGGER.debug("Texture page entry was rejected", failure);
        } finally {
            if (lease != null)
                lease.close();
            if (next != null)
                next.releaseResources();
        }
    }

    protected boolean showTextureScreen(PlayerTextureScreen screen) {
        showScreen(screen);
        return Minecraft.getInstance().screen == screen;
    }

    @Override
    protected void init() {
        if (!hasCurrentWorld() || service.demands() == null)
            return;
        var previousFocus = getFocused();
        var searchFocused = textField != null && textField.isFocused();
        clearWidgets();
        if (browser.catalog() != service.catalog()) {
            rebuildCatalog(service.catalog());
        }
        calculateModelList();

        x = (width - PANEL_WIDTH) / 2;
        y = (height - PANEL_HEIGHT) / 2;
        var previousSearch = textField == null ? "" : textField.getValue();
        var focused = searchFocused;
        textField = new EditBox(font, x + 143, y + 6, 140, 16, Component.literal("YSM Search Box"));
        textField.setValue(previousSearch);
        textField.setTextColor(0xFFF3EFE0);
        textField.setFocused(focused);
        textField.moveCursorToEnd(false);
        addWidget(textField);

        addHeaderButtons();
        addPageButtons();
        var signature = pageSignature();
        if (pageScope != null && pageScope.matches(signature)) {
            for (var slot = 0; slot < pageWidgets.size(); slot++) {
                var widget = pageWidgets.get(slot);
                widget.setX(x + 143 + 55 * (slot % 5));
                widget.setY(y + 28 + 93 * (slot / 5));
                addRenderableWidget(widget);
            }
            if (pageWidgets.contains(previousFocus))
                setFocused(previousFocus);
        } else {
            var previous = pageScope;
            pageScope = service.demands().replacePage(previous, signature);
            clearPageWidgets();
            pageFrame = new com.elfmcys.ysm.client.gui.button.CatalogPageFrame(pageScope, service::createAssetBatch);
            pageScope.action(pageFrame);
            addCatalogButtons(pageFrame.images());
        }
        if (searchFocused)
            setFocused(textField);
    }

    private net.minecraft.client.gui.components.Button.OnPress textureNavigationAction() {
        return ignored -> {
            if (!canOpenTexturePage())
                return;
            var target = currentTextureTarget();
            if (target != null)
                openTexturePage(target);
        };
    }

    /** Model actions live in the left panel header; app actions sit in a strip above the panel. */
    private void addHeaderButtons() {
        var player = Minecraft.getInstance().player;
        var playerCap = player == null ? java.util.Optional.<com.elfmcys.ysm.capability.PlayerAnimatableCapability>empty()
            : EntityCapabilityHolder.get(player, PlayerAnimatableCapabilityProvider.CAP);
        var model = playerCap.map(com.elfmcys.ysm.capability.PlayerAnimatableCapability::getModelRenderTarget)
            .orElse(null);

        // Left panel header row: favourite star, info, textures.
        addRenderableWidget(new FavouriteButton(x + 5, y + 5, 20, 20));
        addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.model.info"), button -> {
            if (model != null && model.info().hasMetadata())
                showScreen(getModelInfoScreen(this, model));
        }).bounds(x + 29, y + 5, 42, 20).build());
        textureButton = Button.builder(Component.translatable("gui.yes_steve_model.model.texture"),
            textureNavigationAction()).bounds(x + 75, y + 5, 58, 20).build();
        addRenderableWidget(textureButton);

        // Category filter next to the search box in the catalog panel.
        addRenderableWidget(CycleButton.<CatalogBrowserState.Category>builder(category -> categoryLabel(category),
            () -> browser.category())
            .withValues(CatalogBrowserState.Category.values())
            .displayOnlyValue()
            .create(x + 290, y + 5, 122, 20, Component.translatable("gui.yes_steve_model.category"),
                (button, category) -> {
                    if (browser.category() != category) {
                        browser.category(category);
                        init();
                    }
                }));

        // Strip above the panel: folder-back (only inside a pack) plus app actions, right-aligned.
        int by = y - 21;
        if (!browser.currentPack().isBlank()) {
            addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.back"),
                button -> backToParent()).bounds(x + 5, by, 44, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.config"),
            button -> showScreen(new ConfigScreen(this))).bounds(x + 199, by, 48, 20)
            .tooltip(net.minecraft.client.gui.components.Tooltip
                .create(Component.translatable("gui.yes_steve_model.config.title"))).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.download"),
            button -> DownloadScreenInterModEvent.openDownloadScreen(this)).bounds(x + 251, by, 60, 20)
            .tooltip(net.minecraft.client.gui.components.Tooltip
                .create(Component.translatable("gui.yes_steve_model.download"))).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.folder"),
            button -> showScreen(new OpenModelFolderScreen(this))).bounds(x + 315, by, 44, 20)
            .tooltip(net.minecraft.client.gui.components.Tooltip
                .create(Component.translatable("gui.yes_steve_model.open_model_folder.open"))).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.refresh"), button -> {
            service.reloadLocalCatalog().whenComplete((result, error) ->
                Minecraft.getInstance().execute(() -> {
                    rebuildCatalog(service.catalog());
                    rebuildWidgets();
                }));
        }).bounds(x + 363, by, 52, 20).build());
    }

    private static Component categoryLabel(CatalogBrowserState.Category category) {
        return switch (category) {
            case ALL -> Component.translatable("gui.yes_steve_model.all_models");
            case AUTH -> Component.translatable("gui.yes_steve_model.auth_models");
            case STAR -> Component.translatable("gui.yes_steve_model.star_models");
        };
    }

    private void addPageButtons() {
        addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.pre_page"), button -> {
            if (browser.page() > 0) {
                browser.page(browser.page() - 1);
                init();
            }
        }).bounds(x + 143, y + 213, 64, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.yes_steve_model.next_page"), button -> {
            if (browser.page() < browser.maxPage()) {
                browser.page(browser.page() + 1);
                init();
            }
        }).bounds(x + 350, y + 213, 64, 20).build());
    }

    private void addCatalogButtons(PageImages assets) {
        var player = minecraft == null ? null : minecraft.player;
        if (player == null) {
            return;
        }
        for (var slot = 0; slot < 10; slot++) {
            var index = slot + browser.page() * 10;
            var xStart = x + 143 + 55 * (slot % 5);
            var yStart = y + 28 + 93 * (slot / 5);
            if (index < browser.packs().size()) {
                var pack = browser.packs().get(index);
                var button = new PackButton(xStart, yStart, 52, 90, pack, packDescriptors.get(pack.hierarchy()), assets,
                    ignored -> {
                        browser.enterPack(pack.hierarchy());
                        init();
                    });
                packButtons.add(button);
                pageWidgets.add(button);
                addRenderableWidget(button);
                continue;
            }
            index -= browser.packs().size();
            if (index >= 0 && index < browser.models().size()) {
                var entry = browser.models().get(index);
                var button = new CatalogModelButton(xStart, yStart, entry, () -> requiresAuthorization(entry),
                    pageFrame, pageScope, new CustomGuiPlayerEntity(), this::selectModel, this::openTexturePage,
                    this::canOpenTexturePage, slot);
                modelButtons.add(button);
                pageWidgets.add(button);
                addRenderableWidget(button);
                continue;
            }
            index -= browser.models().size();
            if (index >= 0 && index < browser.failed().size()) {
                var button = new FailedCatalogModelButton(xStart, yStart, browser.failed().get(index));
                failedButtons.add(button);
                pageWidgets.add(button);
                addRenderableWidget(button);
            }
        }
    }

    private boolean requiresAuthorization(com.elfmcys.ysm.model.catalog.client.entry.ClientCatalogEntry entry) {
        if (!entry.authorizationRequired())
            return false;
        var player = minecraft == null ? null : minecraft.player;
        var auth = player == null ? null
            : EntityCapabilityHolder.get(player, AuthModelsCapabilityProvider.AUTH_MODELS_CAP).orElse(null);
        return auth == null || !auth.containModel(entry.modelHash());
    }

    private void calculateModelList() {
        var player = minecraft == null ? null : minecraft.player;
        var auth = player == null ? null
            : EntityCapabilityHolder.get(player, AuthModelsCapabilityProvider.AUTH_MODELS_CAP).orElse(null);
        browser.filter(textField == null ? "" : textField.getValue(), locale(), Set.of(),
            hash -> auth != null && auth.containModel(hash),
            hash -> service.selection() != null && service.selection().favourite(hash));
    }

    private void rebuildCatalog(ClientCatalogSnapshot next) {
        packDescriptors.clear();
        next.packs().forEach(pack -> packDescriptors.putIfAbsent(pack.hierarchy(), pack));
        browser.rebuild(next);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (!hasCurrentWorld())
            return;
        updatePointer(mouseX, mouseY);
        var currentPage = pageScope;
        if (pageFrame != null)
            pageFrame.prepare(List.copyOf(modelButtons), List.copyOf(packButtons),
                minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true), mouseX, mouseY, Util.getMillis());
        if (!hasCurrentWorld() || pageScope != currentPage || currentPage != null && currentPage.isClosed())
            return;
        RenderUtil.fillGradient(graphics, x, y, x + 135, y + PANEL_HEIGHT, 0xFF222222, 0xFF222222);
        RenderUtil.fillGradient(graphics, x + 138, y, x + PANEL_WIDTH, y + PANEL_HEIGHT, 0xFF222222, 0xFF222222);
        RenderUtil.fillGradient(graphics, x + 351, y + 7, x + 352, y + 21, 0xFFF3EFE0, 0xFFF3EFE0);
        textField.extractRenderState(graphics, mouseX, mouseY, partialTick);
        renderReferenceEntity(graphics, mouseX, mouseY, minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true));

        if (textField.getValue().isEmpty() && !textField.isFocused()) {
            graphics.text(font, Component.translatable("gui.yes_steve_model.search").withStyle(ChatFormatting.ITALIC),
                x + 148, y + 10, 0xFF777777);
        }
        var page = "%d/%d".formatted(browser.page() + 1, browser.maxPage() + 1);
        graphics.text(font, page, x + 138 + (282 - font.width(page)) / 2, y + 223 - font.lineHeight / 2, 0xFFF3EFE0);
        var version = FabricLoader.getInstance().getModContainer(YesSteveModel.MOD_ID)
            .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("dev");
        graphics.text(font, version, x + 2, y + 226, 0xFF000000 | ChatFormatting.DARK_GRAY.getColor());
        if (!browser.currentPack().isBlank()) {
            var path = com.elfmcys.ysm.model.domain.CatalogLocation.directory(browser.currentPack()).entry();
            var truncated = font.plainSubstrByWidth(path, 140);
            graphics.text(font, Component.literal(truncated).withStyle(ChatFormatting.GRAY), x + 53, y - 14,
                0xFFF3EFE0);
        }
        var progress = service.catalogProgress();
        if (progress != null) {
            var loading = CatalogProgressText.of(progress);
            graphics.text(font, loading, x + 210, y + 225,
                0xFF000000 | ChatFormatting.DARK_GRAY.getColor());
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        modelButtons.forEach(button -> button.renderTooltip(graphics, this, mouseX, mouseY));
        failedButtons.forEach(button -> button.renderTooltip(graphics, this, mouseX, mouseY));
        packButtons.forEach(button -> button.renderComponentTooltip(graphics, this, mouseX, mouseY));
    }

    protected void renderReferenceEntity(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        RenderUtil.pushScissor(graphics, x + 5, y + 29, x + 130, y + 200);
        InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, x + 5, y + 29, x + 130, y + 200, 70, 0, mouseX,
            mouseY, player);
        RenderUtil.popScissor(graphics);

        EntityCapabilityHolder.get(player, PlayerAnimatableCapabilityProvider.CAP).ifPresent(capability -> {
            var renderTarget = capability.getModelRenderTarget();
            var fallback =
                capability.getModelHash() == null ? "default" : service.displayPath(capability.getModelHash());
            var name = renderTarget == null ? ModelIdUtil.getFileNameFromPath(fallback)
                : renderTarget.getDisplayName(ModelIdUtil.getFileNameFromPath(fallback));
            var selection = service.selection();
            if (selection != null && selection.isWaitingForSelectionOrInstall())
                name = ".".repeat(1 + (int)((Util.getMillis() / 250L) % 3L));
            var lines = font.split(FormattedText.of(name), 125);
            var lineY = y + 205;
            for (FormattedCharSequence line : lines) {
                graphics.text(font, line, x + (135 - font.width(line)) / 2, lineY, 0xFFF3EFE0);
                lineY += 10;
            }
        });
    }

    @Override
    public void tick() {
        if (!hasCurrentWorld()) {
            // World was replaced under this screen (e.g. server-side dimension/world change);
            // close instead of rendering blank forever.
            minecraft.setScreen(null);
            return;
        }
        if (service.demands() == null || textField == null)
            return;
        if (browser.catalog() != service.catalog()) {
            rebuildCatalog(service.catalog());
            calculateModelList();
        }
        if (pageScope == null || !pageScope.matches(pageSignature()))
            init();
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        pointer.mouseMoved();
        updatePointer(mouseX, mouseY);
        if (textField.mouseClicked(event, doubleClick)) {
            setFocused(textField);
            return true;
        }
        if (textField.isFocused()) {
            textField.setFocused(false);
        }
        var handled = super.mouseClicked(event, doubleClick);
        if (!handled && event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && !browser.currentPack().isBlank()) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
            backToParent();
            return true;
        }
        return handled;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        var previous = textField.getValue();
        if (textField.charTyped(event)) {
            if (!Objects.equals(previous, textField.getValue())) {
                browser.resetPage();
                init();
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int keyCode = event.key();
        pointer.keyPressed();
        if (PlayerModelScreenKey.PLAYER_MODEL_KEY.matches(event) && !textField.isFocused()) {
            onClose();
            return true;
        }
        var previous = textField.getValue();
        if (textField.keyPressed(event)) {
            if (!Objects.equals(previous, textField.getValue())) {
                browser.resetPage();
                init();
            }
            return true;
        }
        var handled = textField.isFocused() && textField.isVisible() && keyCode != GLFW.GLFW_KEY_ESCAPE
            && keyCode != GLFW.GLFW_KEY_TAB || super.keyPressed(event);
        updateKeyboardPointer();
        return handled;
    }

    protected void insertText(String text, boolean overwrite) {
        if (overwrite) {
            textField.setValue(text);
        } else {
            textField.insertText(text);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double delta = scrollY;
        pointer.mouseMoved();
        updatePointer(mouseX, mouseY);
        if (delta != 0 && mouseX > x + 143 && mouseX < x + 430 && mouseY > y + 25 && mouseY < y + 235) {
            if (delta > 0 && browser.page() > 0) {
                browser.page(browser.page() - 1);
                init();
            } else if (delta < 0 && browser.page() < browser.maxPage()) {
                browser.page(browser.page() + 1);
                init();
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void resize(int width, int height) {
        var search = textField == null ? "" : textField.getValue();
        var previousFocus = getFocused();
        var searchFocused = textField != null && textField.isFocused();
        var previousPage = pageScope;
        super.resize(width, height);
        if (textField == null)
            return;
        textField.setValue(search);
        if (searchFocused)
            setFocused(textField);
        else if (pageScope == previousPage && pageWidgets.contains(previousFocus))
            setFocused(previousFocus);
    }

    @Override
    public void removed() {
        closePage();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void clearPageWidgets() {
        modelButtons.clear();
        failedButtons.clear();
        packButtons.clear();
        pageWidgets.clear();
    }

    private void closePage() {
        var previous = pageScope;
        pageScope = null;
        pageFrame = null;
        clearPageWidgets();
        if (previous != null)
            previous.close();
    }

    private void backToParent() {
        browser.backToParent();
        init();
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        pointer.mouseMoved();
        super.mouseMoved(mouseX, mouseY);
        updatePointer(mouseX, mouseY);
    }

    private void updateKeyboardPointer() {
        if (pageScope != null)
            pageScope.pointer(getFocused() instanceof CatalogModelButton card ? card.target() : null);
    }

    private void updatePointer(double mouseX, double mouseY) {
        if (pageScope != null)
            pageScope.pointer(
                pointer.current(minecraft.getLastInputType().isKeyboard(), getFocused(), modelButtons, mouseX, mouseY));
    }

    private PageSignature pageSignature() {
        var result = new ArrayList<Object>(10);
        for (var slot = 0; slot < 10; slot++) {
            var index = slot + browser.page() * 10;
            if (index < browser.packs().size()) {
                var pack = browser.packs().get(index);
                var descriptor = packDescriptors.get(pack.hierarchy());
                result.add(descriptor == null ? "pack:" + pack.hierarchy() : descriptor);
                continue;
            }
            index -= browser.packs().size();
            if (index >= 0 && index < browser.models().size()) {
                var entry = browser.models().get(index);
                result.add("model:" + entry.modelHash() + ":" + entry.content().representation().identity() + ":"
                    + entry.entry() + ":" + entry.origin());
                continue;
            }
            index -= browser.models().size();
            if (index >= 0 && index < browser.failed().size()) {
                result.add("failed:" + browser.failed().get(index));
            } else {
                result.add("empty");
            }
        }
        return new PageSignature(browser.page(), browser.category(), browser.currentPack(),
            textField == null ? "" : textField.getValue(), List.copyOf(result));
    }

    private record PageSignature(int page, CatalogBrowserState.Category category, String pack, String query,
        List<Object> members) {
    }

    private String locale() {
        return Minecraft.getInstance().getLanguageManager().getSelected();
    }

}
