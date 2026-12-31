package com.elfmcys.ysm.client.input;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/**
 * In 26.1.2, KeyMapping categories became {@link KeyMapping.Category} records. Use default namespace + yes_steve_model path to keep the lang key
 * key.category.yes_steve_model unchanged.
 */
public final class YsmKeyCategories {
    public static final KeyMapping.Category YSM =
        KeyMapping.Category.register(Identifier.withDefaultNamespace("yes_steve_model"));

    private YsmKeyCategories() {}
}
