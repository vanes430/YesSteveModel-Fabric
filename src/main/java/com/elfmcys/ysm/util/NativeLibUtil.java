package com.elfmcys.ysm.util;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.natives.NativeRuntime;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Platform;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;
import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.SystemUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

public final class NativeLibUtil {
    /**
     * Path to native library inside mod JAR
     */
    private static final String LIB_PATH = "/META-INF/native/";

    /**
     * Native library filename per platform inside JAR
     */
    private static final String WINDOWS_LIB_NAME = "ysm.dll";
    private static final String LINUX_LIB_NAME = "libysm.so";
    private static final String ANDROID_LIB_NAME = "libysm-android.so";
    private static final String MACOS_LIB_NAME = "libysm.dylib";

    /**
     * Environment variable for native library path during development
     */
    private static final String DEV_LIB_ENV = "YSM_NATIVE_PATH";

    /**
     * X86 64-bit architecture identifier
     */
    private static final String AMD64_ARCH_1 = "amd64";
    private static final String AMD64_ARCH_2 = "x86_64";

    /**
     * ARM 64-bit architecture identifier
     */
    private static final String ARM64_ARCH = "aarch64";
    private static final String ARM64_ARCH_2 = "arm64";

    /**
     * Required environment variable provided by Java launchers on Android
     */
    private static final String MOD_ANDROID_RUNTIME_ENV = "MOD_ANDROID_RUNTIME";

    /**
     * FCL launcher version environment variable
     */
    private static final String FCL_VERSION_CODE_ENV = "FCL_VERSION_CODE";

    /**
     * Zalith 2 launcher version environment variable
     */
    private static final String ZALITH_VERSION_CODE_ENV = "ZALITH_VERSION_CODE";

    /**
     * Minimum supported Zalith 2 launcher version
     */
    private static final int ZALITH_2_MIN_VERSION = 190000;

    /**
     * Whether the current environment can load and run the native library
     */
    private static boolean AVAILABLE = false;

    /**
     * Whether running on a mobile platform, used for platform-specific compatibility
     */
    private static boolean MOBILE_PLATFORM = false;

    /**
     * Message shown when the current platform is unsupported
     */
    private static Component UNSUPPORTED_MSG;
    private static String UNSUPPORTED_MSG_KEY;
    private static Object[] UNSUPPORTED_MSG_CTX;
    private static String UNSUPPORTED_MSG_STR;

    /**
     * Load the core native library
     */
    public static void load() throws IOException {
        String libPath = getDevLibraryPath();

        if (libPath == null) {
            libPath = setupLib();
            if (libPath == null) {
                return;
            }
        }

        if (!loadLibrary(libPath)) {
            return;
        }

        AVAILABLE = true;
    }

    public static boolean isAvailable() {
        return AVAILABLE;
    }

    public static boolean isMobilePlatform() {
        return MOBILE_PLATFORM;
    }

    public static Component getUnsupportedMsg() {
        return UNSUPPORTED_MSG;
    }

    public static String getUnsupportedMsgStr() {
        return UNSUPPORTED_MSG_STR;
    }

    public static String getUnavailableWarningKey() {
        return UNSUPPORTED_MSG_KEY;
    }

    public static Object[] getUnavailableWarningArgs() {
        return UNSUPPORTED_MSG_CTX;
    }

    /**
     * Get the native library path in development environment
     */
    private static String getDevLibraryPath() {
        if (FabricLoader.getInstance().isDevelopmentEnvironment()) {
            String libPath = System.getenv(DEV_LIB_ENV);
            return StringUtil.isNullOrEmpty(libPath) ? null : libPath;
        }
        return null;
    }

    /**
     * Load the native library file
     */
    private static boolean loadLibrary(String libPath) {
        YesSteveModel.LOGGER.info("Loading native lib: {}", libPath);
        Throwable failure;
        try {
            failure = loadLibraryOnLifetimeThread(libPath);
        } catch (Throwable e) {
            return failLibraryLoad(e);
        }
        if (failure != null) {
            return failLibraryLoad(failure);
        }
        return true;
    }

    @Nullable
    private static Throwable loadLibraryOnLifetimeThread(String libPath) {
        var initialized = new CompletableFuture<Throwable>();
        var lifetime = new CountDownLatch(1);
        var thread = new Thread(() -> {
            try {
                NativeRuntime.load(libPath);
                NativeRuntime.initialize(NativeRuntime.JavaConfig.fromLog4j(YesSteveModel.LOGGER.getLevel()));
            } catch (Throwable failure) {
                initialized.complete(failure);
                return;
            }
            initialized.complete(null);
            // make mimalloc happy ＾－＾
            while (true) {
                try {
                    lifetime.await();
                    return;
                } catch (InterruptedException ignored) {
                }
            }
        }, "YSM Native Holder");
        thread.setDaemon(true);
        thread.start();
        return initialized.join();
    }

    private static boolean failLibraryLoad(Throwable failure) {
        YesSteveModel.LOGGER.error("Failed to load native lib", failure);
        setUnsatisfiedRuntimeEnvironmentMsg(failure.getMessage());
        return false;
    }

    /**
     * Configure and extract the native library to the local filesystem
     */
    @Nullable
    private static String setupLib() throws IOException {
        String modVersion = getModVersion();

        // Detect current platform and architecture
        PlatformConfig config = detectPlatformConfig(modVersion);
        if (config == null) {
            return null;
        }

        // Read embedded library file
        byte[] libData = readEmbeddedFile(LIB_PATH + config.libFileName);
        if (libData == null) {
            setUnsupportedBuildMsg();
            return null;
        }

        // Prepare extraction directory
        Path extractPath = prepareExtractPath(config.targetDir);
        String libPath = extractPath.resolve(config.outputFileName).toAbsolutePath().normalize().toString();

        // Write library file
        writeLibData(libPath, libData);

        return libPath;
    }

    /**
     * Detect platform configuration
     */
    @Nullable
    private static PlatformConfig detectPlatformConfig(String modVersion) {
        boolean isX64 = isX64Architecture();
        boolean isAArch64 = isAArch64Architecture();

        if (SystemUtils.IS_OS_WINDOWS) {
            return detectWindowsConfig(modVersion, isX64);
        } else if (SystemUtils.IS_OS_LINUX) {
            return detectLinuxConfig(modVersion, isX64, isAArch64);
        } else if (SystemUtils.IS_OS_MAC) {
            return detectMacOsConfig(modVersion, isAArch64);
        } else {
            setUnsupportedPlatformMsg(SystemUtils.OS_NAME);
            return null;
        }
    }

    /**
     * Detect Windows platform configuration
     */
    @Nullable
    private static PlatformConfig detectWindowsConfig(String modVersion, boolean isX64) {
        if (!isX64) {
            setUnsupportedPlatformMsg(null);
            return null;
        }

        return new PlatformConfig(WINDOWS_LIB_NAME, "ysm-core-" + modVersion + ".dll",
            Path.of(System.getProperty("java.io.tmpdir"), "ysm", "unstable"));
    }

    /**
     * Detect Linux platform configuration
     */
    @Nullable
    private static PlatformConfig detectLinuxConfig(String modVersion, boolean isX64, boolean isAArch64) {
        LibcType libcType = detectLibc();

        if (libcType == LibcType.GNU) {
            return detectGnuLinuxConfig(modVersion, isX64);
        } else if (libcType == LibcType.BIONIC) {
            return detectAndroidConfig(isAArch64);
        } else {
            setUnsupportedPlatformMsg("Linux with unsupported libc");
            return null;
        }
    }

    /**
     * Detect GNU/Linux configuration
     */
    @Nullable
    private static PlatformConfig detectGnuLinuxConfig(String modVersion, boolean isX64) {
        if (!isX64) {
            setUnsupportedPlatformMsg(null);
            return null;
        }

        return new PlatformConfig(LINUX_LIB_NAME, "libysm-core-" + modVersion + ".so",
            Path.of(System.getProperty("user.home"), ".ysm", "unstable"));
    }

    /**
     * Detect macOS configuration
     */
    @Nullable
    static PlatformConfig detectMacOsConfig(String modVersion, boolean isAArch64) {
        if (!isAArch64) {
            setUnsupportedPlatformMsg(null);
            return null;
        }

        return new PlatformConfig(MACOS_LIB_NAME, "libysm-core-" + modVersion + ".dylib",
            Path.of(System.getProperty("user.home"), "Library", "Caches", "ysm", "unstable"));
    }

    /**
     * Detect Android configuration
     */
    @Nullable
    private static PlatformConfig detectAndroidConfig(boolean isAArch64) {
        if (!isAArch64) {
            setUnsupportedPlatformMsg(null);
            return null;
        }

        String modAndroidRuntimeDir = System.getenv(MOD_ANDROID_RUNTIME_ENV);
        if (modAndroidRuntimeDir == null) {
            setUnsupportedLauncherMsg();
            return null;
        }

        MOBILE_PLATFORM = true;
        return new PlatformConfig(ANDROID_LIB_NAME, "libysm-core.so",
            Path.of(modAndroidRuntimeDir).resolve("unstable"));
    }

    /**
     * Prepare extraction directory
     */
    private static Path prepareExtractPath(Path preferredPath) {
        try {
            if (!Files.isDirectory(preferredPath)) {
                Files.createDirectories(preferredPath);
            }
            return preferredPath;
        } catch (Throwable t) {
            YesSteveModel.LOGGER.warn("Failed to create preferred directory, using fallback", t);
            return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve(YesSteveModel.MOD_ID)
                .resolve("cache").resolve("unstable");
        }
    }

    private static String getModVersion() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(YesSteveModel.MOD_ID)
            .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("dev");
    }

    /**
     * Check whether architecture is x86-64
     */
    private static boolean isX64Architecture() {
        return SystemUtils.OS_ARCH.equals(AMD64_ARCH_1) || SystemUtils.OS_ARCH.equals(AMD64_ARCH_2);
    }

    /**
     * Check whether architecture is ARM64
     */
    private static boolean isAArch64Architecture() {
        return isAArch64Architecture(SystemUtils.OS_ARCH);
    }

    static boolean isAArch64Architecture(String arch) {
        return ARM64_ARCH.equals(arch) || ARM64_ARCH_2.equals(arch);
    }

    /**
     * Write library file data (handling concurrent multi-instance access)
     */
    private static void writeLibData(String libPath, byte[] libData) throws IOException {
        File libFile = new File(libPath);

        if (libFile.exists()) {
            byte[] existingLibData = FileUtils.readFileToByteArray(libFile);
            if (Arrays.equals(libData, existingLibData)) {
                // File already exists with identical content; skip rewrite
                return;
            }
        }

        FileUtils.writeByteArrayToFile(libFile, libData, false);
    }

    /**
     * Read an embedded file from the JAR
     */
    private static byte @Nullable [] readEmbeddedFile(String filePath) throws IOException {
        URL url = YesSteveModel.class.getResource(filePath);
        if (url == null) {
            return null;
        }

        try (InputStream stream = url.openStream()) {
            return IOUtils.readFully(stream, stream.available());
        }
    }

    /**
     * Detect the C library type on Linux
     */
    public static LibcType detectLibc() {
        try {
            NativeLibrary lib = NativeLibrary.getInstance(Platform.C_LIBRARY_NAME);
            if (lib != null) {
                // Detect Android Bionic
                if (hasFunction(lib, "android_set_abort_message")) {
                    return LibcType.BIONIC;
                }
                // Detect GNU libc
                if (hasFunction(lib, "gnu_get_libc_version")) {
                    return LibcType.GNU;
                }
            }
        } catch (Throwable e) {
            YesSteveModel.LOGGER.error("Unable to detect libc type", e);
        }
        return LibcType.UNSUPPORTED;
    }

    /**
     * Check whether the specified function exists in the library
     */
    private static boolean hasFunction(NativeLibrary lib, String functionName) {
        try {
            return lib.getFunction(functionName) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void setUnsupportedPlatformMsg(@Nullable String hint) {
        if (hint == null) {
            hint = SystemUtils.OS_NAME + " " + SystemUtils.OS_ARCH;
        }
        UNSUPPORTED_MSG = Component.translatable("error.yes_steve_model.unsupported_platform", hint);
        UNSUPPORTED_MSG_KEY = "error.yes_steve_model.unsupported_platform_ext";
        UNSUPPORTED_MSG_CTX = new Object[] {hint};
        UNSUPPORTED_MSG_STR = "[YSM] Current platform is unsupported: " + hint;
    }

    private static void setUnsatisfiedRuntimeEnvironmentMsg(@NotNull String hint) {
        UNSUPPORTED_MSG = Component.translatable("error.yes_steve_model.unsatisfied_runtime_env", hint);
        UNSUPPORTED_MSG_KEY = "error.yes_steve_model.unsatisfied_runtime_env_ext";
        UNSUPPORTED_MSG_CTX = new Object[] {hint};
        UNSUPPORTED_MSG_STR = "[YSM] Unsatisfied runtime environment: " + hint;
    }

    private static void setUnsupportedBuildMsg() {
        String hint = SystemUtils.OS_NAME + " " + SystemUtils.OS_ARCH;
        UNSUPPORTED_MSG = Component.translatable("error.yes_steve_model.unsatisfied_build", hint);
        UNSUPPORTED_MSG_KEY = "error.yes_steve_model.unsatisfied_build_ext";
        UNSUPPORTED_MSG_CTX = new Object[] {hint};
        UNSUPPORTED_MSG_STR = "[YSM] This build does not support current platform: " + hint;
    }

    private static void setUnsupportedLauncherMsg() {
        // FCL version info
        String fclVersion = System.getenv(FCL_VERSION_CODE_ENV);
        if (StringUtils.isNotBlank(fclVersion)) {
            UNSUPPORTED_MSG = Component.translatable("error.yes_steve_model.old_launcher", "FCL", "1.2.6.7");
            UNSUPPORTED_MSG_KEY = "error.yes_steve_model.old_launcher_ext";
            UNSUPPORTED_MSG_CTX = new Object[] {"FCL", "1.2.6.7"};
            UNSUPPORTED_MSG_STR = "[YSM] Current FCL launcher is old version";
            return;
        }

        // Zalith version info
        String zalithVersion = System.getenv(ZALITH_VERSION_CODE_ENV);
        if (StringUtils.isNotBlank(zalithVersion)) {
            int version = Integer.parseInt(zalithVersion);
            if (version < ZALITH_2_MIN_VERSION) {
                UNSUPPORTED_MSG = Component.translatable("error.yes_steve_model.old_launcher", "Zalith 1", "1.4.1.1");
                UNSUPPORTED_MSG_KEY = "error.yes_steve_model.old_launcher_ext";
                UNSUPPORTED_MSG_CTX = new Object[] {"Zalith 1", "1.4.1.1"};
                UNSUPPORTED_MSG_STR = "[YSM] Current Zalith 1 launcher is old version";
            } else {
                UNSUPPORTED_MSG =
                    Component.translatable("error.yes_steve_model.old_launcher", "Zalith 2", "2.0.0_beta-20251118a");
                UNSUPPORTED_MSG_KEY = "error.yes_steve_model.old_launcher_ext";
                UNSUPPORTED_MSG_CTX = new Object[] {"Zalith 2", "2.0.0_beta-20251118a"};
                UNSUPPORTED_MSG_STR = "[YSM] Current Zalith 2 launcher is old version";
            }
            return;
        }

        UNSUPPORTED_MSG = Component.translatable("error.yes_steve_model.unsupported_launcher");
        UNSUPPORTED_MSG_STR = "[YSM] Current launcher is unsupported";
    }

    /**
     * Platform configuration
     *
     * @param libFileName library filename inside JAR
     * @param outputFileName output library filename
     * @param targetDir target directory
     */
    record PlatformConfig(String libFileName, String outputFileName, Path targetDir) {
    }

    /**
     * C library type enum
     */
    public enum LibcType {
        /**
         * Unsupported type
         */
        UNSUPPORTED,
        /**
         * GNU C Library (glibc) - standard Linux C library
         */
        GNU,
        /**
         * MUSL C Library - lightweight C library used by distros like Alpine Linux
         */
        MUSL,
        /**
         * Bionic C Library - Android C library
         */
        BIONIC
    }
}
