package nl.whitemcwizard.universalsettings.ui;

import net.minecraft.network.chat.MutableComponent;
//? if <1.19 {
/*import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
*///?} else {
import net.minecraft.network.chat.Component;
//?}

/** Component factories; before 1.19 every kind of text was its own class. */
public final class Texts {

    private Texts() {
    }

    public static MutableComponent translatable(String key, Object... args) {
        //? if <1.19 {
        /*return new TranslatableComponent(key, args);
        *///?} else {
        return Component.translatable(key, args);
        //?}
    }

    public static MutableComponent literal(String text) {
        //? if <1.19 {
        /*return new TextComponent(text);
        *///?} else {
        return Component.literal(text);
        //?}
    }

    public static MutableComponent empty() {
        return literal("");
    }
}
