package nl.whitemcwizard.universalsettings.ui;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
//? if >=1.19.4 {
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.FrameLayout;
//?} else {
/*import nl.whitemcwizard.universalsettings.ui.compat.FrameLayout;
import nl.whitemcwizard.universalsettings.ui.compat.StringWidget;
*///?}
//? if >=1.20.2 {
import net.minecraft.client.gui.layouts.LinearLayout;
//?} else if >=1.19.4 {
/*import net.minecraft.client.gui.layouts.GridLayout;
*///?} else {
/*import nl.whitemcwizard.universalsettings.ui.compat.GridLayout;
*///?}
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.Collection;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Prompt for a profile name, used by the new/rename/duplicate actions. */
public class NameProfileScreen extends BaseScreen {

    static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9 _-]{1,32}");

    private final Screen parent;
    private final String initialValue;
    private final Consumer<String> onConfirm;
    // Names that would overwrite an existing profile.
    private final Set<String> takenNames;
    private EditBox nameBox;
    private StringWidget errorWidget;
    private Button doneButton;

    public NameProfileScreen(Screen parent, Component title, String initialValue, Consumer<String> onConfirm) {
        this(parent, title, initialValue, Set.of(), onConfirm);
    }

    public NameProfileScreen(Screen parent, Component title, String initialValue,
                             Collection<String> takenNames, Consumer<String> onConfirm) {
        super(title);
        this.parent = parent;
        this.initialValue = initialValue;
        this.takenNames = Set.copyOf(takenNames);
        this.onConfirm = onConfirm;
    }

    private boolean isTaken(String name) {
        return takenNames.contains(name);
    }

    @Override
    protected void init() {
        super.init();
        //? if >=1.20.2 {
        LinearLayout layout = LinearLayout.vertical().spacing(8);
        //?} else {
        /*GridLayout grid = new GridLayout().rowSpacing(8);
        GridLayout.RowHelper layout = grid.createRowHelper(1);
        *///?}
        layout.defaultCellSetting().alignHorizontallyCenter();
        layout.addChild(new StringWidget(this.title, this.font));
        String previous = nameBox != null ? nameBox.getValue() : initialValue;
        //? if >=1.20.2 {
        nameBox = layout.addChild(new EditBox(this.font, 200, 20,
                Texts.translatable("universalsettings.profiles.nameHint")));
        //?} else {
        /*nameBox = layout.addChild(new EditBox(this.font, 0, 0, 200, 20,
                Texts.translatable("universalsettings.profiles.nameHint")));
        *///?}
        nameBox.setMaxLength(32);
        errorWidget = layout.addChild(new StringWidget(324, 9, Texts.empty(), this.font));
        //? if >=1.20.2 {
        LinearLayout buttons = layout.addChild(LinearLayout.horizontal().spacing(8));
        //?} else {
        /*GridLayout.RowHelper buttons = layout.addChild(new GridLayout().columnSpacing(8)).createRowHelper(2);
        *///?}
        doneButton = buttons.addChild(Buttons.builder(CommonComponents.GUI_DONE, button -> confirm()).width(96).build());
        buttons.addChild(Buttons.builder(CommonComponents.GUI_CANCEL, button -> onClose()).width(96).build());
        //? if >=1.20.2 {
        layout.visitWidgets(this::addRenderableWidget);
        layout.arrangeElements();
        FrameLayout.centerInRectangle(layout, this.getRectangle());
        //?} else if >=1.19.4 {
        /*grid.visitWidgets(this::addRenderableWidget);
        grid.arrangeElements();
        FrameLayout.centerInRectangle(grid, this.getRectangle());
        *///?} else {
        /*grid.visitWidgets(this::addRenderableWidget);
        grid.arrangeElements();
        FrameLayout.centerInScreen(grid, this);
        *///?}
        nameBox.setResponder(this::validate);
        nameBox.setValue(previous);
        validate(previous);
        this.setInitialFocus(nameBox);
    }

    private void validate(String value) {
        String name = value.trim();
        boolean valid = VALID_NAME.matcher(name).matches();
        boolean taken = valid && isTaken(name);
        doneButton.active = valid && !taken;
        Component error = Texts.empty();
        if (taken) {
            error = Texts.translatable("universalsettings.profiles.nameTaken").withStyle(ChatFormatting.RED);
        } else if (!valid && !name.isEmpty()) {
            error = Texts.translatable("universalsettings.profiles.invalidName").withStyle(ChatFormatting.RED);
        }
        errorWidget.setMessage(error);
    }

    private void confirm() {
        String name = nameBox.getValue().trim();
        if (!VALID_NAME.matcher(name).matches() || isTaken(name)) {
            return;
        }
        Screens.set(this.minecraft,parent);
        onConfirm.accept(name);
    }

    @Override
    public void onClose() {
        Screens.set(this.minecraft,parent);
    }
}
