package net.fabricmc.loader.api;

public interface FabricLoader {
    String environment = "CLIENT";

    static FabricLoader getInstance() {
        return new FabricLoader() {
            @Override
            public Object getEnvironmentType() {
                return environment;
            }

            @Override
            public boolean isModLoaded(String id) {
                return true;
            }

            @Override
            public java.util.Optional<ModContainer> getModContainer(String id) {
                return java.util.Optional.empty();
            }
        };
    }

    Object getEnvironmentType();

    boolean isModLoaded(String id);

    java.util.Optional<ModContainer> getModContainer(String id);
}
