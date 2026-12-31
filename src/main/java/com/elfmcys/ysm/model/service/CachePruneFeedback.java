package com.elfmcys.ysm.model.service;

import com.elfmcys.ysm.diagnostics.StorageTrace;
import com.elfmcys.ysm.model.domain.PublicFailure;
import com.elfmcys.ysm.model.storage.ModelStorageInfra;
import com.mojang.brigadier.Command;
import java.util.ArrayDeque;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;

/**
 * Committed per-root feedback for cache maintenance commands.
 *
 * <p>
 * Execution: the owning host submits, consumes and closes on its own thread. Messages follow durable outcomes.
 */
public final class CachePruneFeedback implements AutoCloseable {
    private final ModelStorageInfra storage;
    private final ArrayDeque<Pending> pending = new ArrayDeque<>();

    public CachePruneFeedback(ModelStorageInfra storage) {
        this.storage = storage;
    }

    public int schedule(boolean all, BooleanSupplier current, Consumer<Component> success,
        Consumer<Component> failure) {
        pending.addLast(new Pending(storage.pruneNext(all), all, current, success, failure));
        return Command.SINGLE_SUCCESS;
    }

    public void tick() {
        for (int remaining = pending.size(); remaining > 0; remaining--) {
            var command = pending.removeFirst();
            if (!command.current().getAsBoolean()) {
                command.reset().close();
                continue;
            }
            var results = command.reset().poll();
            if (results == null) {
                pending.addLast(command);
                continue;
            }
            command.reset().close();
            report(command, results);
        }
    }

    @Override
    public void close() {
        for (var command : pending)
            command.reset().close();
        pending.clear();
    }

    private void report(Pending command, List<ModelStorageInfra.PruneReset> results) {
        for (var result : results) {
            var region = Component.translatable(
                result.local() ? result.global() ? "commands.ysm.cache.local_global" : "commands.ysm.cache.local"
                    : "commands.ysm.cache.global");
            if (result.succeeded()) {
                command.success().accept(Component.translatable(command.all() && result.global()
                    ? "commands.ysm.cache.scheduled_all" : "commands.ysm.cache.scheduled", region));
            } else {
                var reason = result.failure() == null ? String.valueOf(result.storage())
                    : PublicFailure.summary(result.failure());
                com.elfmcys.ysm.YesSteveModel.LOGGER.warn("Cache prune-next reset failed: {} {}", result.root(),
                    reason, result.failure());
                command.failure().accept(Component.translatable("commands.ysm.cache.failure", region, reason));
            }
        }
        if (!storage.paths().globalEnabled())
            command.success().accept(Component.translatable("commands.ysm.cache.global_disabled"));
    }

    private record Pending(ModelStorageInfra.PruneResetLease reset, boolean all, BooleanSupplier current,
        Consumer<Component> success, Consumer<Component> failure) {
    }
}
