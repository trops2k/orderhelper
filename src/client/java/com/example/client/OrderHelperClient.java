package com.example.client;

import com.example.client.mixin.AbstractSignEditScreenAccessor;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.Locale;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

public final class OrderHelperClient implements ClientModInitializer {
    static final Config CFG = new Config();
    static final Bot BOT = new Bot();
    private KeyMapping menuKey;
    private KeyMapping toggleKey;

    @Override
    public void onInitializeClient() {
        this.menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.orderhelper.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, KeyMapping.Category.MISC
        ));
        this.toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.orderhelper.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, KeyMapping.Category.MISC
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (this.menuKey.consumeClick()) {
                client.setScreen(new ConfigScreen(client.screen));
            }
            while (this.toggleKey.consumeClick()) {
                BOT.toggle(client);
            }
            BOT.tick(client);
        });
    }

    static String plain(ItemStack stack) {
        StringBuilder b = new StringBuilder(stack.getHoverName().getString());
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore != null) {
            for (Component line : lore.lines()) {
                b.append('\n').append(line.getString());
            }
        }
        return b.toString().toLowerCase(Locale.ROOT);
    }

    static final class Config {
        boolean spawnerMode = true;
        boolean playerMode = false;
        String player = "";
        String searchTerm = "bone";
        String itemId = "minecraft:bone";
        int spawnerPages = 5;
        int delayTicks = 7;
    }

    enum State {
        IDLE, OPEN_ORDER, OPEN_SEARCH, ENTER_SEARCH, FIND_ITEM, FIND_ORDER,
        DELIVERY, CONFIRM, WAIT_RESULT, SPAWNER_CHECK, SPAWNER_DROP,
        SPAWNER_COLLECT, SPAWNER_SELL, SPAWNER_WAIT
    }

    static final class Bot {
        boolean running = false;
        State state = State.IDLE;
        int wait = 0;
        int noItemTicks = 0;
        int spawnerWaitTicks = 0;
        int spawnerDroppedPages = 0;
        int collectTicks = 0;
        boolean spawnerSold = false;
        BlockPos spawnerPos = null;

        void toggle(Minecraft c) {
            this.running = !this.running;
            if (this.running) {
                this.spawnerPos = null;
                this.spawnerDroppedPages = 0;
                this.collectTicks = 0;
                if (CFG.spawnerMode) this.detectSpawner(c);
                this.state = CFG.spawnerMode ? State.SPAWNER_CHECK : State.OPEN_ORDER;
                this.wait = 1;
                this.msg(c, "§aOrderHelper aktiviert!");
            } else {
                this.state = State.IDLE;
                this.msg(c, "§cOrderHelper gestoppt");
            }
        }

        void msg(Minecraft c, String text) {
            if (c.player != null) c.player.displayClientMessage(Component.literal(text), true);
        }

        void detectSpawner(Minecraft c) {
            if (this.spawnerPos != null || c.player == null || c.level == null) return;
            if (c.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                if (c.level.getBlockState(hit.getBlockPos()).is(Blocks.SPAWNER)) {
                    this.spawnerPos = hit.getBlockPos();
                    this.msg(c, "§aSpawner erkannt (Fadenkreuz)");
                    return;
                }
            }
            BlockPos center = c.player.blockPosition();
            BlockPos closest = null;
            double bestDist = Double.MAX_VALUE;
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-4, -3, -4), center.offset(4, 3, 4))) {
                if (c.level.getBlockState(pos).is(Blocks.SPAWNER)) {
                    double d = pos.distSqr(center);
                    if (d < bestDist) {
                        bestDist = d;
                        closest = pos.immutable();
                    }
                }
            }
            if (closest != null) {
                this.spawnerPos = closest;
                this.msg(c, "§aSpawner in der Nähe erkannt!");
            }
        }
        void tick(Minecraft c) {
            if (!this.running || c.player == null || c.gameMode == null) return;
            if (this.wait-- > 0) return;

            if (!CFG.spawnerMode && !this.hasTarget(c)) {
                this.noItemTicks++;
                if (this.noItemTicks % 60 == 1) {
                    this.msg(c, "§eWarte auf Ziel-Items im Inventar...");
                }
                return;
            }
            this.noItemTicks = 0;

            AbstractContainerMenu menu = c.player.containerMenu;

            switch (this.state) {
                case OPEN_ORDER -> {
                    this.sendOrder(c);
                    this.state = State.OPEN_SEARCH;
                    this.pause(15);
                }
                case OPEN_SEARCH -> {
                    if (!this.isHandled(c)) {
                        this.sendOrder(c);
                        this.pause(15);
                        return;
                    }
                    if (CFG.playerMode && !CFG.player.isBlank()) {
                        this.state = State.FIND_ORDER;
                        this.pause();
                        return;
                    }
                    int search = this.findSearchButton(c, menu);
                    if (search >= 0) {
                        this.click(c, menu, search);
                        this.state = State.ENTER_SEARCH;
                        this.pause(6);
                    } else {
                        this.sendOrder(c);
                        this.pause(18);
                    }
                }
                case ENTER_SEARCH -> {
                    if (c.screen instanceof AbstractSignEditScreen sign) {
                        AbstractSignEditScreenAccessor acc = (AbstractSignEditScreenAccessor) sign;
                        String[] lines = acc.orderhelper$getMessages();
                        String term = CFG.searchTerm.trim();
                        boolean replaced = false;
                        for (int i = 0; i < lines.length; i++) {
                            if (lines[i] != null && lines[i].toLowerCase(Locale.ROOT).contains("suchbegriff")) {
                                lines[i] = term;
                                replaced = true;
                            }
                        }
                        if (!replaced && lines.length > 0) {
                            lines[Math.min(1, lines.length - 1)] = term;
                        }
                        acc.orderhelper$setMessage(term);
                        sign.onClose();
                        this.state = State.FIND_ITEM;
                        this.pause(14);
                    } else {
                        this.pause(2);
                    }
                }
                case FIND_ITEM -> {
                    if (!this.isHandled(c)) {
                        this.pause(2);
                        return;
                    }
                    int slot = this.findTargetItemSlot(c, menu);
                    if (slot >= 0) {
                        this.click(c, menu, slot);
                        this.state = State.FIND_ORDER;
                        this.pause();
                    } else {
                        this.state = State.OPEN_ORDER;
                        this.pause();
                    }
                }
                case FIND_ORDER -> {
                    if (!this.isHandled(c)) {
                        this.state = State.OPEN_ORDER;
                        return;
                    }
                    int slot = this.findBestOrder(c, menu);
                    if (slot >= 0) {
                        this.click(c, menu, slot);
                        this.state = State.DELIVERY;
                        this.pause();
                    } else {
                        int next = this.findByText(c, menu, "nächste seite", "naechste seite");
                        if (next >= 0) {
                            this.click(c, menu, next);
                            this.pause(10);
                        } else {
                            this.state = State.OPEN_ORDER;
                            this.pause();
                        }
                    }
                }
                case DELIVERY -> {
                    if (!this.isHandled(c)) {
                        this.pause(10);
                        return;
                    }
                    int all = this.findByText(c, menu, "ganzes inventar liefern");
                    if (all >= 0) {
                        this.click(c, menu, all);
                        this.state = State.CONFIRM;
                        this.pause();
                    } else {
                        this.state = State.FIND_ORDER;
                        this.pause(10);
                    }
                }
                case CONFIRM -> {
                    if (!this.isHandled(c)) {
                        this.state = State.OPEN_ORDER;
                        return;
                    }
                    int ok = this.findByText(c, menu, "bestätigen", "bestaetigen", "du lieferst:");
                    if (ok >= 0) {
                        this.click(c, menu, ok);
                        this.state = State.WAIT_RESULT;
                        this.pause();
                    } else {
                        this.state = State.DELIVERY;
                        this.pause();
                    }
                }
                case WAIT_RESULT -> {
                    if (!this.hasTarget(c)) {
                        if (CFG.spawnerMode) {
                            c.player.closeContainer();
                            if (this.spawnerSold) {
                                this.spawnerSold = false;
                                this.spawnerWaitTicks = 54000;
                                this.state = State.SPAWNER_WAIT;
                                this.pause(40);
                                return;
                            }
                            this.spawnerDroppedPages = 0;
                            this.state = State.SPAWNER_CHECK;
                            this.pause(20);
                        }
                        return;
                    }
                    if (this.isHandled(c) && this.findByText(c, menu, "bestätigen", "bestaetigen") >= 0) {
                        this.state = State.CONFIRM;
                    } else {
                        this.state = State.DELIVERY;
                    }
                    this.pause();
                }
                case SPAWNER_CHECK -> {
                    if (!this.isHandled(c) || !this.isSpawnerGui(c, menu)) {
                        this.openSpawner(c);
                        this.pause(12);
                        return;
                    }
                    if (this.spawnerHasArrows(c, menu)) {
                        this.state = State.SPAWNER_SELL;
                        this.pause();
                        return;
                    }
                    if (this.spawnerDroppedPages >= CFG.spawnerPages || this.isInventoryAlmostFull(c)) {
                        c.player.closeContainer();
                        this.state = State.OPEN_ORDER;
                        this.pause(8);
                        return;
                    }
                    this.state = State.SPAWNER_DROP;
                    this.pause();
                }
                case SPAWNER_DROP -> {
                    if (!this.isHandled(c) || !this.isSpawnerGui(c, menu)) {
                        this.state = State.SPAWNER_CHECK;
                        this.pause(10);
                        return;
                    }
                    int drop = this.findByText(c, menu, "ganze seite droppen", "ganze seite");
                    if (drop >= 0) {
                        this.click(c, menu, drop);
                        this.spawnerDroppedPages++;
                        this.collectTicks = 0;
                        c.player.closeContainer();
                        this.state = State.SPAWNER_COLLECT;
                        this.pause(20);
                    } else {
                        this.state = State.SPAWNER_CHECK;
                        this.pause(10);
                    }
                }
                case SPAWNER_COLLECT -> {
                    this.collectTicks++;
                    if (this.hasTarget(c) || this.collectTicks >= 4) {
                        if (this.spawnerSold) {
                            this.state = State.OPEN_ORDER;
                        } else if (this.spawnerDroppedPages >= CFG.spawnerPages || this.isInventoryAlmostFull(c)) {
                            this.state = State.OPEN_ORDER;
                        } else {
                            this.state = State.SPAWNER_CHECK;
                        }
                        this.pause();
                        return;
                    }
                    this.pause(10);
                }
                case SPAWNER_SELL -> {
                    if (!this.isHandled(c)) {
                        this.pause(10);
                        return;
                    }
                    int confirm = this.findByText(c, menu, "verkauf bestätigen", "verkauf bestaetigen", "bestätigen", "bestaetigen");
                    if (confirm >= 0) {
                        this.click(c, menu, confirm);
                        c.player.closeContainer();
                        this.spawnerDroppedPages = 0;
                        this.spawnerSold = true;
                        this.collectTicks = 0;
                        this.state = State.SPAWNER_COLLECT;
                        this.pause(20);
                        return;
                    }
                    int sell = this.findByText(c, menu, "alles verkaufen", "verkaufe alle items");
                    if (sell >= 0) {
                        this.click(c, menu, sell);
                        this.pause(10);
                    } else {
                        this.state = State.SPAWNER_CHECK;
                        this.pause(10);
                    }
                }
                case SPAWNER_WAIT -> {
                    if (this.spawnerWaitTicks > 0) {
                        this.spawnerWaitTicks--;
                        this.pause(0);
                    } else {
                        this.state = State.SPAWNER_CHECK;
                        this.pause();
                    }
                }
                default -> {}
            }
        }

        void pause() { this.wait = Math.max(3, CFG.delayTicks); }
        void pause(int ticks) { this.wait = ticks; }
        boolean isHandled(Minecraft c) { return c.screen instanceof AbstractContainerScreen<?>; }

        void sendOrder(Minecraft c) {
            if (c.player == null || c.player.connection == null) return;
            String cmd = (CFG.playerMode && !CFG.player.isBlank()) ? "order " + CFG.player.trim() : "order";
            c.player.connection.sendCommand(cmd);
        }

        void click(Minecraft c, AbstractContainerMenu menu, int slot) {
            if (c.gameMode != null && c.player != null) {
                c.gameMode.handleInventoryMouseClick(menu.containerId, slot, 0, ClickType.PICKUP, c.player);
            }
        }

        boolean hasTarget(Minecraft c) {
            Identifier id = Identifier.tryParse(CFG.itemId);
            if (id == null || c.player == null) return false;
            for (int i = 0; i < c.player.getInventory().getContainerSize(); i++) {
                ItemStack s = c.player.getInventory().getItem(i);
                if (!s.isEmpty() && BuiltInRegistries.ITEM.getKey(s.getItem()).equals(id)) return true;
            }
            return false;
        }

        boolean isInventoryAlmostFull(Minecraft c) {
            if (c.player == null) return false;
            int empty = 0;
            for (int i = 0; i < 36; i++) {
                if (c.player.getInventory().getItem(i).isEmpty()) empty++;
            }
            return empty <= 2;
        }

        int findSearchButton(Minecraft c, AbstractContainerMenu menu) {
            for (Slot s : menu.slots) {
                if (s.container == c.player.getInventory()) continue;
                ItemStack st = s.getItem();
                if (!st.isEmpty() && st.is(Items.OAK_SIGN) && plain(st).contains("suche")) return s.index;
            }
            return -1;
        }

        int findTargetItemSlot(Minecraft c, AbstractContainerMenu menu) {
            Identifier id = Identifier.tryParse(CFG.itemId);
            if (id == null) return -1;
            for (Slot s : menu.slots) {
                if (s.container == c.player.getInventory()) continue;
                ItemStack st = s.getItem();
                if (!st.isEmpty() && BuiltInRegistries.ITEM.getKey(st.getItem()).equals(id)) return s.index;
            }
            return -1;
        }

        int findByText(Minecraft c, AbstractContainerMenu menu, String... needles) {
            for (Slot s : menu.slots) {
                if (s.container == c.player.getInventory()) continue;
                if (!s.getItem().isEmpty()) {
                    String x = plain(s.getItem());
                    for (String n : needles) {
                        if (x.contains(n)) return s.index;
                    }
                }
            }
            return -1;
        }

        void openSpawner(Minecraft c) {
            this.detectSpawner(c);
            if (this.spawnerPos == null) {
                this.msg(c, "§cKein Spawner gefunden! Schau einen an.");
                return;
            }
            if (c.player != null && c.gameMode != null) {
                Vec3 hitVec = Vec3.atUpCenterOf(this.spawnerPos);
                BlockHitResult hit = new BlockHitResult(hitVec, Direction.UP, this.spawnerPos, false);
                c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND, hit);
                c.player.swing(InteractionHand.MAIN_HAND);
            }
        }

        boolean isSpawnerGui(Minecraft c, AbstractContainerMenu menu) {
            for (Slot s : menu.slots) {
                if (s.container != c.player.getInventory() && !s.getItem().isEmpty()) {
                    String text = plain(s.getItem());
                    if ((text.contains("spawner") && text.contains("seite ")) || text.contains("ganze seite droppen")) return true;
                }
            }
            return false;
        }

        boolean spawnerHasArrows(Minecraft c, AbstractContainerMenu menu) {
            for (int i = 0; i < 45 && i < menu.slots.size(); i++) {
                Slot s = menu.slots.get(i);
                if (s.container != c.player.getInventory() && !s.getItem().isEmpty() && s.getItem().is(Items.ARROW)) return true;
            }
            return false;
        }

        int findBestOrder(Minecraft c, AbstractContainerMenu menu) {
            Identifier id = Identifier.tryParse(CFG.itemId);
            if (id == null) return -1;
            int best = -1;
            double bestPrice = -1.0;
            for (Slot s : menu.slots) {
                if (s.container == c.player.getInventory()) continue;
                ItemStack st = s.getItem();
                if (!st.isEmpty()) {
                    String x = plain(st);
                    if (BuiltInRegistries.ITEM.getKey(st.getItem()).equals(id) || x.contains(id.getPath().replace('_', ' '))) {
                        double p = this.parsePrice(x);
                        if (p > bestPrice) {
                            bestPrice = p;
                            best = s.index;
                        }
                    }
                }
            }
            return best;
        }

        double parsePrice(String x) {
            double best = 0.0;
            String cleaned = x.replace(",", "");
            int idx = cleaned.indexOf('$');
            while (idx >= 0) {
                int start = idx + 1;
                while (start < cleaned.length() && cleaned.charAt(start) == ' ') start++;
                int end = start;
                boolean dot = false;
                while (end < cleaned.length()) {
                    char ch = cleaned.charAt(end);
                    if (Character.isDigit(ch)) end++;
                    else if (ch == '.' && !dot) { dot = true; end++; }
                    else break;
                }
                if (end > start) {
                if (end > start) {
                    try { best = Math.max(best, Double.parseDouble(cleaned.substring(start, end))); } catch (Exception ignored) {}
                }
                idx = cleaned.indexOf('$', idx + 1);
            }
            return best;
        }
    }
}
