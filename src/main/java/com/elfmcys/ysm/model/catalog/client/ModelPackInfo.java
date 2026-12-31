package com.elfmcys.ysm.model.catalog.client;

import com.elfmcys.ysm.model.domain.CatalogLocation;
import com.elfmcys.ysm.model.domain.ModelPackDescriptor;
import com.elfmcys.ysm.util.ModelIdUtil;
import java.util.HashMap;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

public class ModelPackInfo {
    /** Full canonical directory address; source prefixes do not create navigation nodes. */
    private final String hierarchy;
    private final String name;
    private final String desc;
    /**
     * Max 260 x 450, the ModelButton size at 2K resolution with GUI scale 5.
     */
    private final @Nullable AbstractTexture icon;
    private final @Nullable Map<String, Map<String, String>> lang;

    public ModelPackInfo(String hierarchy, String name, String desc, @Nullable AbstractTexture icon,
        @Nullable Map<String, Map<String, String>> lang) {
        this.hierarchy = hierarchy;
        this.name = name;
        this.desc = desc;
        this.icon = icon;
        this.lang = lang;
    }

    public static ModelPackInfo from(ModelPackDescriptor descriptor) {
        var languages = new HashMap<String, Map<String, String>>();
        descriptor.translations().forEach((locale, text) -> {
            var entries = new HashMap<String, String>();
            if (text.name() != null)
                entries.put("name", text.name());
            if (text.description() != null)
                entries.put("description", text.description());
            languages.put(locale, Map.copyOf(entries));
        });
        var directory = CatalogLocation.directory(descriptor.hierarchy()).entry();
        var name = StringUtils.defaultIfBlank(descriptor.name(), ModelIdUtil.getLastFolderName(directory));
        return new ModelPackInfo(descriptor.hierarchy(), name, descriptor.description(), null, Map.copyOf(languages));
    }

    @NotNull
    public String hierarchy() {
        return hierarchy;
    }

    @NotNull
    public String name() {
        return name;
    }

    @Nullable
    public String desc() {
        return desc;
    }

    @Nullable
    public AbstractTexture icon() {
        return icon;
    }

    @Nullable
    public Map<String, Map<String, String>> lang() {
        return lang;
    }
}
