package nl.whitemcwizard.universalsettings.ui;

import net.minecraft.client.gui.components.Button;
//? if >=1.19.4 {
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.FrameLayout;
//?} else {
/*import nl.whitemcwizard.universalsettings.ui.compat.FrameLayout;
import nl.whitemcwizard.universalsettings.ui.compat.MultiLineTextWidget;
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
import net.minecraft.network.chat.Component;
import nl.whitemcwizard.universalsettings.profile.ProfileData;
import nl.whitemcwizard.universalsettings.sync.SyncManager;

import java.util.List;

/**
 * One-time choice shown over the title screen when the player already has a
 * synced profile but this install's local settings are not vanilla defaults.
 */
public class FirstRunScreen extends BaseScreen {

    private final Screen parent;
    private final ProfileData remoteProfile;
    private final List<String> existingNames;
    private final int differingCount;
    //? if >=1.20.2 {
    private LinearLayout layout;
    //?} else {
    /*private GridLayout layout;
    *///?}

    public FirstRunScreen(Screen parent, ProfileData remoteProfile, List<String> existingNames, int differingCount) {
        super(Texts.translatable("universalsettings.firstrun.title"));
        this.parent = parent;
        this.remoteProfile = remoteProfile;
        this.existingNames = existingNames;
        this.differingCount = differingCount;
    }

    @Override
    protected void init() {
        super.init();
        // Built here, not in the field: before 1.19.4 a resize runs init again.
        //? if >=1.20.2 {
        this.layout = LinearLayout.vertical().spacing(8);
        //?} else {
        /*this.layout = new GridLayout().rowSpacing(8);
        *///?}
        this.layout.defaultCellSetting().alignHorizontallyCenter();
        //? if >=1.20.2 {
        var rows = this.layout;
        //?} else {
        /*GridLayout.RowHelper rows = this.layout.createRowHelper(1);
        *///?}
        rows.addChild(new StringWidget(this.title, this.font));
        rows.addChild(new MultiLineTextWidget(
                Texts.translatable("universalsettings.firstrun.message",
                        remoteProfile.name(), differingCount), this.font)
                .setMaxWidth(this.width - 50)
                .setCentered(true));
        rows.addChild(Buttons.builder(
                Texts.translatable("universalsettings.firstrun.useSynced"),
                button -> {
                    SyncManager.get().acceptRemoteProfile(remoteProfile);
                    onClose();
                }).width(250).build());
        rows.addChild(Buttons.builder(
                Texts.translatable("universalsettings.firstrun.keep"),
                button -> Screens.set(this.minecraft,new NameProfileScreen(this,
                        Texts.translatable("universalsettings.firstrun.keepTitle"),
                        SyncManager.deviceProfileName(), existingNames,
                        name -> {
                            SyncManager.get().keepLocalAsNewProfile(name);
                            onClose();
                        }))).width(250).build());
        rows.addChild(Buttons.builder(
                Texts.translatable("universalsettings.firstrun.later"),
                button -> onClose()).width(250)
                .tooltip(Texts.translatable("universalsettings.firstrun.later.tooltip"))
                .build());
        this.layout.visitWidgets(this::addRenderableWidget);
        this.repositionElements();
    }

    //? if >=1.19.4
    @Override
    protected void repositionElements() {
        this.layout.arrangeElements();
        //? if >=1.19.4 {
        FrameLayout.centerInRectangle(this.layout, this.getRectangle());
        //?} else {
        /*FrameLayout.centerInScreen(this.layout, this);
        *///?}
    }

    @Override
    public void onClose() {
        Screens.set(this.minecraft,parent);
    }
}
