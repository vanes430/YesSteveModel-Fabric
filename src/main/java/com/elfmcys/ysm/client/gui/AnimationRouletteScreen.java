package com.elfmcys.ysm.client.gui;

import com.elfmcys.ysm.util.RenderUtil;
import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.client.gui.button.*;
import com.elfmcys.ysm.client.event.PlayerMoveEvent;
import com.elfmcys.ysm.client.input.AnimationRouletteKey;
import com.elfmcys.ysm.client.input.ExtraAnimationKey;
import com.elfmcys.ysm.client.lang.LanguageManager;
import com.elfmcys.ysm.model.resource.client.ModelRenderTarget;
import com.elfmcys.ysm.config.ClientConfig;
import com.elfmcys.ysm.client.entity.AnimatableEntity;
import com.elfmcys.ysm.info.roulette.forms.ConfigActionRoute;
import com.elfmcys.ysm.model.service.ClientModelActions;
import com.google.common.collect.Lists;
import it.unimi.dsi.fastutil.objects.ObjectList;
import com.elfmcys.ysm.proto.mixel.common.StringPairProto;
import com.elfmcys.ysm.proto.mixel.manifest.info.ConfigFormsProto;
import com.elfmcys.ysm.proto.mixel.manifest.info.ExtraAnimationButtonProto;
import com.elfmcys.ysm.proto.mixel.manifest.info.ExtraAnimationClassifyProto;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import com.mojang.blaze3d.vertex.*;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.MutablePair;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.Nullable;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.LinkedList;
import java.util.List;
import java.util.Map;

/**
 * Radial animation picker. The wheel itself is custom-drawn (it is the feature); every button and config form
 * around it uses plain vanilla widgets with text labels.
 */
public class AnimationRouletteScreen extends Screen {
    private static final String SPEC_PREFIX = "#";
    private static final String SPEC_RETURN = "#return";

    /**
     * Localization key template for config text
     */
    private static final String CONFIG_TITLE = "properties.extra_animation_buttons.%s.config_forms.%s.title";
    private static final String CONFIG_DESC = "properties.extra_animation_buttons.%s.config_forms.%s.description";
    private static final String CONFIG_LABELS = "properties.extra_animation_buttons.%s.config_forms.%s.labels.%s";

    private static final int MAX_ROULETTE_COUNT = 8;

    /**
     * Caches current page state so the last opened page is remembered each time
     */
    private static final LinkedList<Pair<String, Integer>> CACHE = Lists.newLinkedList();
    /**
     * Caches the model id when the wheel is opened, used for resetting wheel data
     */
    private static String MODEL_ID = "";

    private int x;
    private int y;
    private int selectId = -1;
    private int hoverConfigId = -1;
    private ExtraAnimationButtonProto configButtons = null;
    private Pair<String, Integer> current;

    /**
     * Current Y scroll offset of the config page
     */
    private int configScrollY = 0;
    /**
     * Maximum scrollable offset of the config page
     */
    private int maxScrollY = 0;
    /**
     * Buttons to scroll config up and down
     */
    @Nullable
    private Button scrollConfigUpBtn;
    @Nullable
    private Button scrollConfigDownBtn;

    private final ObjectList<StringPairProto> extraAnimations;
    private final Map<String, ExtraAnimationButtonProto> buttonMap;
    private final Map<String, ExtraAnimationClassifyProto> classifyMap;
    private final AnimatableEntity<?> animatableEntity;
    private final ModelRenderTarget model;
    private final long expressionGeneration;
    private final ClientModelActions.AnimationSource animationSource;
    private final List<Runnable> configRefreshers = new LinkedList<>();
    /** Widgets belonging to the scrollable config column; rendered with the scroll offset. */
    private final List<AbstractWidget> configFormWidgets = new LinkedList<>();

    public AnimationRouletteScreen(Map<String, ExtraAnimationButtonProto> buttonMap,
        Map<String, ExtraAnimationClassifyProto> classifyMap, ModelRenderTarget clientModel,
        ClientModelActions.AnimationSource animationSource) {
        super(Component.literal("Animation Roulette GUI"));
        this.model = clientModel;
        this.animationSource = animationSource;
        this.animatableEntity = animationSource.player();
        this.expressionGeneration = animationSource.generation();
        this.classifyMap = classifyMap;
        this.buttonMap = buttonMap;

        // Read cache
        this.current = CACHE.peekLast();
        if (this.current != null && this.classifyMap.containsKey(current.getLeft())) {
            this.extraAnimations = this.classifyMap.get(current.getLeft()).extraAnimation();
        } else {
            this.extraAnimations = clientModel.info().getExtraAnimations();
            CACHE.clear();
            CACHE.add(MutablePair.of(StringUtils.EMPTY, this.current == null ? 0 : this.current.getRight()));
            this.current = CACHE.peekLast();
        }
    }

    public AnimationRouletteScreen(String modelId, ModelRenderTarget model,
        ClientModelActions.AnimationSource animationSource) {
        super(Component.literal("Animation Roulette GUI"));
        this.model = model;
        this.animationSource = animationSource;
        this.animatableEntity = animationSource.player();
        this.expressionGeneration = animationSource.generation();
        this.classifyMap = model.info().getExtraAnimationClassifications();
        this.buttonMap = model.info().getExtraAnimationButtons();

        // Reset wheel cache if ID differs from cached ID
        if (!MODEL_ID.equals(modelId)) {
            CACHE.clear();
            MODEL_ID = modelId;
        }
        // Read cache
        if (CACHE.isEmpty()) {
            CACHE.add(MutablePair.of(StringUtils.EMPTY, 0));
        }
        this.current = CACHE.peekLast();
        if (this.classifyMap.containsKey(current.getLeft())) {
            this.extraAnimations = this.classifyMap.get(current.getLeft()).extraAnimation();
        } else {
            this.extraAnimations = model.info().getExtraAnimations();
            CACHE.clear();
            CACHE.add(MutablePair.of(StringUtils.EMPTY, this.current.getRight()));
            this.current = CACHE.peekLast();
        }
    }

    @Override
    protected void init() {
        this.clearWidgets();
        this.configRefreshers.clear();
        this.configFormWidgets.clear();

        if (expressionGeneration <= 0 || animatableEntity.getExpressionRuntime().generation() != expressionGeneration) {
            onClose();
            return;
        }

        this.x = width / 2 - 70;
        this.y = height / 2 - 8;
        if (this.extraAnimations.size() < (current.getRight() * MAX_ROULETTE_COUNT + 1)) {
            current.setValue(0);
        }
        if (this.extraAnimations.size() <= this.selectId) {
            this.selectId = 0;
        }

        if (this.animatableEntity.getEntity() instanceof Player) {
            // If entity is a player, add the lock button with a plain text label.
            this.addRenderableWidget(new LockButton(this.x - 32, this.y - 10, 64, 20));
        }

        // Page turn buttons
        this.addRenderableWidget(
            Button.builder(Component.literal("<"), button -> this.pageUp()).bounds(this.x + 128, this.y - 102, 28, 20)
                .build());
        this.addRenderableWidget(
            Button.builder(Component.literal(">"), button -> this.pageDown()).bounds(this.x + 242, this.y - 102, 28, 20)
                .build());

        // Add back button
        Component name = Component.translatable("gui.yes_steve_model.model.return");
        this.addRenderableWidget(Button.builder(name, button -> this.clickReturn())
            .bounds(this.x + 125, this.y - 70, 145, 22).build());

        // Config button
        if (configButtons != null) {
            // Config up/down scroll buttons
            this.scrollConfigUpBtn = Button.builder(Component.literal("▲"), button -> {
                this.configScrollUp(50);
                if (this.configScrollY == 0 && this.scrollConfigUpBtn != null) {
                    this.scrollConfigUpBtn.active = false;
                }
                if (this.scrollConfigDownBtn != null) {
                    this.scrollConfigDownBtn.active = true;
                }
            }).bounds(this.x + 244, this.y - 46, 26, 20).build();
            this.scrollConfigDownBtn = Button.builder(Component.literal("▼"), button -> {
                this.configScrollDown(50);
                if (this.configScrollY == this.maxScrollY && this.scrollConfigDownBtn != null) {
                    this.scrollConfigDownBtn.active = false;
                }
                if (this.scrollConfigUpBtn != null) {
                    this.scrollConfigUpBtn.active = true;
                }
            }).bounds(this.x + 244, this.y + 90, 26, 20).build();
            this.addRenderableWidget(this.scrollConfigUpBtn);
            this.addRenderableWidget(this.scrollConfigDownBtn);

            final int[] yOffset = {-46};
            final int[] index = {0};
            for (ConfigFormsProto configForm : configButtons.configForms()) {
                this.addConfigForms(configForm, yOffset, index);
            }
        }
    }

    private void addConfigForms(ConfigFormsProto configForm, int[] yOffset, int[] index) {
        var route = new ConfigActionRoute(configButtons.id(), index[0]);
        if (configForm.type().equals("checkbox")) {
            var result = animatableEntity.readConfigBoolean(expressionGeneration, route);
            this.addConfigCheckbox(configForm, route, result, yOffset, index);
            yOffset[0] += 20;
            index[0]++;
            this.maxScrollY = Math.max(0, yOffset[0] - 110);
        }

        if (configForm.type().equals("range")) {
            var result = animatableEntity.readConfigFloat(expressionGeneration, route);
            this.addConfigSlider(configForm, route, result, yOffset, index);
            yOffset[0] += 26;
            index[0]++;
            this.maxScrollY = Math.max(0, yOffset[0] - 110);
        }

        if (configForm.type().equals("radio")) {
            var result = animatableEntity.readConfigFloat(expressionGeneration, route);
            addRadioGroup(configForm, route, result, yOffset, index);
        }
    }

    private void addRadioGroup(ConfigFormsProto radioForms, ConfigActionRoute route, float result, int[] yOffset,
        int[] index) {
        var labels = radioForms.labels();
        if (labels.isEmpty()) {
            yOffset[0] += 14;
            index[0]++;
            return;
        }

        String titleStr = LanguageManager.getI18n(this.model, CONFIG_TITLE.formatted(this.configButtons.id(), index[0]),
            radioForms.title());
        String descStr = LanguageManager.getI18n(this.model, CONFIG_DESC.formatted(this.configButtons.id(), index[0]),
            radioForms.description());

        // Title as a plain vanilla text widget; description as tooltip.
        var title = new StringWidget(Component.literal(titleStr), font);
        title.setPosition(this.x + 125, this.y + yOffset[0]);
        title.setMaxWidth(115);
        if (StringUtils.isNotBlank(descStr)) {
            title.setTooltip(Tooltip.create(Component.literal(descStr)));
        }
        this.addRenderableOnly(title);
        configFormWidgets.add(title);

        // One CycleButton cycles through the radio options — the vanilla pattern for single-choice.
        var values = new java.util.ArrayList<String>(labels.size());
        var display = new java.util.HashMap<String, String>(labels.size());
        for (int i = 0; i < labels.size(); i++) {
            var label = labels.get(i);
            var labelStr = LanguageManager.getI18n(this.model,
                CONFIG_LABELS.formatted(this.configButtons.id(), index[0], i), label.name());
            values.add(label.name());
            display.put(label.name(), labelStr);
        }
        int selectedIndex = Mth.clamp(Math.round(result), 0, labels.size() - 1);
        var initial = labels.get(selectedIndex).name();

        var cycle = CycleButton.<String>builder(name -> Component.literal(display.getOrDefault(name, name)), () -> initial)
            .withValues(values).displayOnlyValue()
            .create(this.x + 125, this.y + yOffset[0] + 12, 115, 20,
                Component.translatable("gui.yes_steve_model.roulette.config_choice"),
                (button, name) -> {
                    int labelIndex = values.indexOf(name);
                    try {
                        ClientModelActions.submitConfigLabel(animatableEntity, expressionGeneration, route, name,
                            labelIndex);
                    } catch (RuntimeException exception) {
                        YesSteveModel.LOGGER.error(exception);
                    }
                });
        if (StringUtils.isNotBlank(descStr)) {
            cycle.setTooltip(Tooltip.create(Component.literal(descStr)));
        }
        this.addRenderableWidget(cycle);
        configFormWidgets.add(cycle);

        // Keep the displayed value in sync if the config changes elsewhere.
        configRefreshers.add(() -> {
            float currentValue = animatableEntity.readConfigFloat(expressionGeneration, route);
            int currentIndex = Mth.clamp(Math.round(currentValue), 0, labels.size() - 1);
            var wanted = labels.get(currentIndex).name();
            if (!wanted.equals(cycle.getValue()))
                cycle.setValue(wanted);
        });

        yOffset[0] = yOffset[0] + 40;
        index[0] = index[0] + 1;
        this.maxScrollY = Math.max(0, yOffset[0] - 110);
    }

    private void addConfigSlider(ConfigFormsProto rangeForms, ConfigActionRoute route, float result, int[] yOffset,
        int[] index) {
        String titleStr = LanguageManager.getI18n(this.model, CONFIG_TITLE.formatted(this.configButtons.id(), index[0]),
            rangeForms.title());
        String descStr = LanguageManager.getI18n(this.model, CONFIG_DESC.formatted(this.configButtons.id(), index[0]),
            rangeForms.description());

        var slider = new ConfigSlider(this.x + 125, this.y + yOffset[0], 115, Component.literal(titleStr), result,
            this.animatableEntity, expressionGeneration, route, rangeForms.step(), rangeForms.min(), rangeForms.max());
        if (StringUtils.isNotBlank(descStr)) {
            slider.setTooltip(Tooltip.create(Component.literal(descStr)));
        }
        this.addRenderableWidget(slider);
        configFormWidgets.add(slider);
    }

    private void addConfigCheckbox(ConfigFormsProto checkboxForms, ConfigActionRoute route, boolean result,
        int[] yOffset, int[] index) {
        String titleStr = LanguageManager.getI18n(this.model, CONFIG_TITLE.formatted(this.configButtons.id(), index[0]),
            checkboxForms.title());
        String descStr = LanguageManager.getI18n(this.model, CONFIG_DESC.formatted(this.configButtons.id(), index[0]),
            checkboxForms.description());

        var checkbox = Checkbox.builder(Component.literal(titleStr), font)
            .pos(this.x + 125, this.y + yOffset[0]).maxWidth(115).selected(result)
            .onValueChange((box, value) -> {
                try {
                    ClientModelActions.submitConfigBoolean(animatableEntity, expressionGeneration, route, value);
                } catch (RuntimeException exception) {
                    YesSteveModel.LOGGER.error(exception);
                }
            }).build();
        if (StringUtils.isNotBlank(descStr)) {
            checkbox.setTooltip(Tooltip.create(Component.literal(descStr)));
        }
        this.addRenderableWidget(checkbox);
        configFormWidgets.add(checkbox);
    }

    @Override
    public void tick() {
        if (animatableEntity.getExpressionRuntime().generation() != expressionGeneration) {
            onClose();
            return;
        }
        configRefreshers.forEach(Runnable::run);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        String patText = StringUtils.joinWith(" > ", CACHE.stream().map(Pair::getLeft).toArray());
        var pathLine = font.plainSubstrByWidth(
            Component.translatable("gui.yes_steve_model.roulette.path", patText).getString(), 84);
        RenderUtil.drawCenteredString(graphics, font, Component.literal(pathLine), this.x + 199, this.y - 100,
            0xFFFFFF);

        this.drawRouletteBg(graphics, mouseX, mouseY);
        this.drawRouletteText(graphics);
        this.drawPageText(graphics);

        // Render normal widgets (everything that is not part of the scrollable config column).
        for (Renderable renderable : children().stream().filter(Renderable.class::isInstance)
            .map(Renderable.class::cast).toList()) {
            if (!(renderable instanceof AbstractWidget widget) || !configFormWidgets.contains(widget)) {
                renderable.extractRenderState(graphics, mouseX, mouseY, partialTick);
            }
        }

        RenderUtil.pushScissor(graphics, 0, this.y - 46, this.width, this.y + 110);
        if (mouseY < (this.y - 46) || (this.y + 110) < mouseY) {
            // Mouse is outside scroll area; set mouseY to -1000 to prevent widget hover
            mouseY = -1000;
        } else {
            // Render config widgets accounting for offset
            mouseY += this.configScrollY;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(0, -this.configScrollY);
        for (AbstractWidget widget : configFormWidgets) {
            widget.extractRenderState(graphics, mouseX, mouseY, partialTick);
        }
        graphics.pose().popMatrix();
        RenderUtil.popScissor(graphics);

        this.drawTooltips(graphics, mouseX, mouseY);
    }

    private void drawTooltips(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (-1 < selectId && selectId < extraAnimations.size()) {
            String key = extraAnimations.get(selectId).key();
            String descKey = "properties.extra_animation.%s.desc".formatted(key);
            String desc = LanguageManager.getI18n(this.model, descKey, StringUtils.EMPTY);
            if (StringUtils.isNotBlank(desc)) {
                List<FormattedCharSequence> split = font.split(Component.literal(desc), 240);
                graphics.setTooltipForNextFrame(font, split, mouseX, mouseY);
            }
        }
    }

    private void drawPageText(GuiGraphicsExtractor graphics) {
        graphics.fill(this.x + 157, this.y - 87, this.x + 238, this.y - 72, 0xCF000000);
        String pageText =
            String.format("%d/%d", current.getRight() + 1, (this.extraAnimations.size() - 1) / MAX_ROULETTE_COUNT + 1);
        RenderUtil.drawCenteredString(graphics, font, pageText, this.x + 197, this.y - 83,
            ChatFormatting.AQUA.getColor());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double scroll = scrollY;
        if (scroll < 0) {
            // Scroll wheel on left half of screen, scroll config on right half
            if (mouseX < this.x + 110) {
                this.pageDown();
            } else {
                this.configScrollDown(20);
            }
            return true;
        }
        if (scroll > 0) {
            // Scroll wheel on left half of screen, scroll config on right half
            if (mouseX < this.x + 110) {
                this.pageUp();
            } else {
                this.configScrollUp(20);
            }
            return true;
        }
        return false;
    }

    private void pageUp() {
        current.setValue(Math.max(0, current.getRight() - 1));
    }

    private void pageDown() {
        int page = (current.getRight() + 1) * MAX_ROULETTE_COUNT;
        if (this.extraAnimations.size() > page) {
            current.setValue(current.getRight() + 1);
        }
    }

    private void configScrollUp(int count) {
        this.configScrollY = Math.max(0, this.configScrollY - count);
    }

    private void configScrollDown(int count) {
        this.configScrollY = Math.min(this.maxScrollY, this.configScrollY + count);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        if (-1 < selectId && selectId < extraAnimations.size()) {
            // Click on normal screen
            Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            String selectKey = extraAnimations.get(selectId).key();
            if (SPEC_RETURN.equals(selectKey)) {
                // If #return, this is the custom back button
                this.clickReturn();
            } else if (selectKey.startsWith(SPEC_PREFIX)) {
                // If key starts with #, a subpage was selected
                this.clickClassify(selectKey);
            } else {
                // Otherwise perform default behavior
                this.clickDefault(selectKey);
            }
        } else if (-1 < hoverConfigId && hoverConfigId < extraAnimations.size()) {
            // Click config button
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            // Double-check just in case
            String selectValue = extraAnimations.get(hoverConfigId).value_();
            if (selectValue.startsWith(SPEC_PREFIX)) {
                selectValue = selectValue.substring(SPEC_PREFIX.length());
                if (this.buttonMap.containsKey(selectValue)) {
                    clickConfig(selectValue);
                }
            }
        }

        for (GuiEventListener listener : this.children()) {
            double mouseYOffset = mouseY;
            // Config widgets must account for scroll offset
            if (listener instanceof AbstractWidget widget && configFormWidgets.contains(widget)) {
                mouseYOffset = mouseY + this.configScrollY;
            }
            if (listener.mouseClicked(new MouseButtonEvent(mouseX, mouseYOffset, new MouseButtonInfo(button, 0)),
                false)) {
                this.setFocused(listener);
                if (button == 0) {
                    this.setDragging(true);
                }
                return true;
            }
        }

        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (AnimationRouletteKey.ANIMATION_ROULETTE_KEY.matches(event)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    private void clickConfig(String buttonName) {
        this.configButtons = this.buttonMap.get(buttonName);
        this.configScrollY = 0;
        this.maxScrollY = 0;
        this.init();
    }

    private void clickDefault(String selectKey) {
        LocalPlayer player = this.minecraft.player;
        boolean acted = ClientModelActions.playSelfAnimation(animationSource, selectKey);
        if (acted && player != null && ClientConfig.PRINT_ANIMATION_ROULETTE_MSG.get()) {
            MutableComponent component =
                Component.translatable("message.yes_steve_model.model.animation_roulette.play", selectKey);
            player.sendSystemMessage(component);
        }
        this.minecraft.setScreen(null);
    }

    /** Play immediately locally (local player entity only); matches once server sync arrives */
    private void playLocally(String animationName) {
        if (this.animatableEntity instanceof com.elfmcys.ysm.client.entity.CustomPlayerEntity playerEntity
            && playerEntity.getEntity() == this.minecraft.player) {
            playerEntity.playExtraAnimation(animationName);
        }
    }

    private void clickClassify(String selectKey) {
        // Allow at most 5 nesting levels
        if (CACHE.size() > 5) {
            LocalPlayer player = this.minecraft.player;
            if (player != null) {
                player.sendSystemMessage(Component.translatable("gui.yes_steve_model.roulette.too_long"));
            }
            return;
        }
        String key = selectKey.substring(SPEC_PREFIX.length());
        if (classifyMap.containsKey(key)) {
            CACHE.addLast(MutablePair.of(key, 0));
            AnimationRouletteScreen screen =
                new AnimationRouletteScreen(this.buttonMap, this.classifyMap, this.model, this.animationSource);
            Minecraft.getInstance().setScreen(screen);
        }
    }

    private void clickReturn() {
        if (CACHE.size() > 1) {
            CACHE.removeLast();
            AnimationRouletteScreen screen =
                new AnimationRouletteScreen(this.buttonMap, this.classifyMap, this.model, this.animationSource);
            Minecraft.getInstance().setScreen(screen);
        } else {
            this.minecraft.setScreen(null);
        }
    }

    public static void addRootClassify(String keyName) {
        CACHE.clear();
        CACHE.addLast(MutablePair.of("", 0));
        CACHE.addLast(MutablePair.of(keyName, 0));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void drawRouletteText(GuiGraphicsExtractor graphics) {
        float startDeg = Mth.PI / MAX_ROULETTE_COUNT;
        int remainSize = extraAnimations.size() - current.getRight() * MAX_ROULETTE_COUNT;
        int radius = 65;

        for (int i = 0; i < Math.min(MAX_ROULETTE_COUNT, remainSize); i++) {
            int index = i + current.getRight() * 8;
            int xPos = (int)(x + radius * Mth.cos(startDeg));
            int yPos = (int)(y + radius * Mth.sin(startDeg) - font.lineHeight / 2f);
            var animation = extraAnimations.get(index);
            String animationValue = animation.value_();

            boolean isClassify = animation.key().startsWith(SPEC_PREFIX);
            boolean hasConfig = animationValue.startsWith(SPEC_PREFIX);

            // If it has config
            if (hasConfig) {
                String configValue = animationValue.substring(SPEC_PREFIX.length());
                if (buttonMap.containsKey(configValue)) {
                    ExtraAnimationButtonProto button = buttonMap.get(configValue);
                    animationValue = button.name();

                    int configR = 35;
                    int configIconX = (int)(x + configR * Mth.cos(startDeg));
                    int configIconY = (int)(y + configR * Mth.sin(startDeg) - font.lineHeight / 2f);
                    RenderUtil.drawCenteredString(graphics, font,
                        Component.literal("⚙").withStyle(ChatFormatting.BOLD, ChatFormatting.GOLD), configIconX,
                        configIconY, 0xFFFFFF);
                }
            }

            // Draw text
            if (StringUtils.isNoneBlank(animationValue)) {
                String key = LanguageManager.getI18n(this.model,
                    "properties.extra_animation.%s".formatted(animation.key()), animationValue);
                MutableComponent name = Component.literal(key);
                this.drawAnimationName(graphics, name, xPos, yPos, isClassify);
            } else {
                String key = LanguageManager.getI18n(this.model,
                    "properties.extra_animation.%s".formatted(animation.key()), String.valueOf(index));
                MutableComponent name = Component.literal(key);
                graphics.centeredText(font, name, xPos, yPos - 8, 0xFFF3EFE0);
            }
            // Only show keybindings on page 0
            // Do not show keybindings in category menus either
            if (current.getRight() == 0 && CACHE.size() == 1) {
                this.drawKeyMappingName(graphics, index, xPos, yPos);
            }
            startDeg = startDeg + 2 * Mth.PI / MAX_ROULETTE_COUNT;
        }
    }

    private void drawKeyMappingName(GuiGraphicsExtractor graphics, int index, int xPos, int yPos) {
        MutableComponent keyText = Component.literal("[ ").withStyle(ChatFormatting.YELLOW);
        KeyMapping keyMapping = ExtraAnimationKey.EXTRA_ANIMATION_KEYS.get(index);
        if (keyMapping.isUnbound()) {
            keyText.append(Component.translatable("key.yes_steve_model.extra_animation.none"));
        } else {
            keyText.append(keyMapping.getTranslatedKeyMessage());
        }
        keyText.append(" ]");
        graphics.centeredText(font, keyText, xPos, yPos + 4, 0xFFF3EFE0);
    }

    private void drawAnimationName(GuiGraphicsExtractor graphics, MutableComponent name, int xPos, int yPos,
        boolean isClassify) {
        int maxLength = 50;
        int lineHeight = font.lineHeight;

        if (isClassify) {
            name = name.withStyle(ChatFormatting.RED);
        }
        var split = font.split(name, maxLength);
        int yoffset = yPos - split.size() * lineHeight + 2;
        // Only the first wheel page can bind keys
        // Category menus should not show keybindings either
        if (current.getRight() != 0 || CACHE.size() > 1) {
            // Shift down by two rows
            yoffset = yoffset + lineHeight;
        }
        for (FormattedCharSequence sequence : split) {
            graphics.centeredText(font, sequence, xPos, yoffset, 0xFFF3EFE0);
            yoffset = yoffset + lineHeight;
        }
    }

    private void drawRouletteBg(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // extraAnimations may be null
        if (this.extraAnimations.isEmpty()) {
            return;
        }

        List<FanSlice> slices = new ObjectArrayList<>();
        int count = 8;
        float theta = (float)Mth.atan2(mouseY - y, mouseX - x);
        if (theta < 0) {
            theta = Mth.PI * 2 + theta;
        }
        float distance = Mth.sqrt(Mth.square(mouseY - y) + Mth.square(mouseX - x));
        boolean isSelected = false;
        boolean isConfigSelected = false;

        for (int i = 0; i < Math.min(8, extraAnimations.size() - current.getRight() * 8); i++) {
            float spacingDeg = Mth.PI / 90;
            float startDeg = (2 * Mth.PI / count) * i + spacingDeg;
            float endDeg = (2 * Mth.PI / count) * (i + 1) - spacingDeg;
            int index = i + current.getRight() * 8;
            boolean hasConfig = extraAnimations.get(index).value_().startsWith(SPEC_PREFIX);

            isSelected = onDrawFan(slices, startDeg, theta, endDeg, distance, isSelected, hasConfig, i);

            boolean isConfigHover = startDeg < theta && theta < endDeg && 20 < distance && distance < 50;
            if (hasConfig) {
                if (isConfigHover) {
                    slices.add(new FanSlice(15, 50, startDeg, endDeg, 0xf000ceff));
                    isConfigSelected = true;
                    this.hoverConfigId = index;
                } else {
                    slices.add(new FanSlice(25, 50, startDeg, endDeg, 0x7000ceff));
                }
            }
        }
        if (!isSelected) {
            this.selectId = -1;
        }
        if (!isConfigSelected) {
            this.hoverConfigId = -1;
        }

        // 26.1.2: immediate-mode Tesselator was removed; submit custom GUI elements instead (per official 2.6.5)
        ScreenRectangle scissor = RenderUtil.peekScissor(graphics);
        ScreenRectangle bounds = new ScreenRectangle(this.x, this.y, this.width, this.height);
        RenderUtil.submitGuiElement(graphics, new GuiElementRenderState() {
            @Override
            public void buildVertices(VertexConsumer consumer) {
                for (FanSlice slice : slices) {
                    float alpha = (slice.color() >> 24 & 255) / 255.0F;
                    float red = (slice.color() >> 16 & 255) / 255.0F;
                    float green = (slice.color() >> 8 & 255) / 255.0F;
                    float blue = (slice.color() & 255) / 255.0F;
                    consumer.addVertex(x + slice.rOut() * Mth.cos(slice.startDeg()),
                        y + slice.rOut() * Mth.sin(slice.startDeg()), 0).setColor(red, green, blue, alpha);
                    consumer.addVertex(x + slice.rIn() * Mth.cos(slice.startDeg()),
                        y + slice.rIn() * Mth.sin(slice.startDeg()), 0).setColor(red, green, blue, alpha);
                    consumer.addVertex(x + slice.rIn() * Mth.cos(slice.endDeg()),
                        y + slice.rIn() * Mth.sin(slice.endDeg()), 0).setColor(red, green, blue, alpha);
                    consumer.addVertex(x + slice.rOut() * Mth.cos(slice.endDeg()),
                        y + slice.rOut() * Mth.sin(slice.endDeg()), 0).setColor(red, green, blue, alpha);
                }
            }

            @Override
            public RenderPipeline pipeline() {
                return RenderPipelines.GUI;
            }

            @Override
            public TextureSetup textureSetup() {
                return TextureSetup.noTexture();
            }

            @Nullable
            @Override
            public ScreenRectangle scissorArea() {
                return scissor;
            }

            @Override
            public ScreenRectangle bounds() {
                return bounds;
            }
        });
    }

    private record FanSlice(float rIn, float rOut, float startDeg, float endDeg, int color) {
    }

    private boolean onDrawFan(List<FanSlice> slices, float startDeg, float theta, float endDeg, float distance,
        boolean isSelected, boolean hasConfig, int i) {
        boolean hovered = startDeg < theta && theta < endDeg && 50 < distance && distance < 100;
        if (hovered) {
            isSelected = true;
            this.selectId = i + current.getRight() * 8;
        }
        if (hovered && i < extraAnimations.size()) {
            if (hasConfig) {
                slices.add(new FanSlice(50, 115, startDeg, endDeg, 0xf0FFB100));
                slices.add(new FanSlice(25, 50, startDeg, endDeg, 0x90000000));
            } else {
                slices.add(new FanSlice(25, 115, startDeg, endDeg, 0xf0FFB100));
            }
        } else {
            slices.add(new FanSlice(25, 105, startDeg, endDeg, 0x90000000));
        }

        return isSelected;
    }

    /** Lock toggle with a plain text label that reflects the current state. */
    private static final class LockButton extends Button {
        LockButton(int x, int y, int width, int height) {
            super(x, y, width, height, Component.empty(), button -> PlayerMoveEvent.switchLock(), DEFAULT_NARRATION);
        }

        @Override
        public Component getMessage() {
            return PlayerMoveEvent.isLocked() ? Component.translatable("gui.yes_steve_model.roulette.lock_on")
                : Component.translatable("gui.yes_steve_model.roulette.lock_off");
        }

        @Override
        public void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            extractDefaultSprite(graphics);
            extractDefaultLabel(graphics.textRenderer());
        }
    }

}
