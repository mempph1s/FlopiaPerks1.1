package ru.flopia.flopiaperks;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.ShulkerBox;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class FlopiaPerks extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    public static final String VIP = "flopiaperks.rank.vip";
    public static final String VIP_PLUS = "flopiaperks.rank.vipplus";
    public static final String ADMIN = "flopiaperks.admin";

    private static final List<String> VIP_PARTICLES = List.of(
            "HEART", "FLAME", "SOUL_FIRE_FLAME", "HAPPY_VILLAGER", "CRIT", "ENCHANT", "NOTE");
    private static final List<String> ALL_PARTICLES = List.of(
            "HEART", "FLAME", "SOUL_FIRE_FLAME", "HAPPY_VILLAGER", "CRIT", "ENCHANT", "NOTE",
            "PORTAL", "WITCH", "END_ROD", "SNOWFLAKE", "DRIPPING_WATER", "CHERRY_LEAVES",
            "TOTEM_OF_UNDYING", "DRAGON_BREATH", "ELECTRIC_SPARK", "SCULK_SOUL", "GLOW");

    private final Map<UUID, PlayerSettings> settings = new HashMap<>();
    private final Map<UUID, ShulkerSession> shulkerSessions = new HashMap<>();
    private File playersFile;
    private YamlConfiguration playersYaml;
    private BukkitTask particleTask;
    private Method scaleAttributeMethod;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadPlayerData();
        registerCommand("perks");
        registerCommand("perksadmin");
        for (String command : List.of("hat", "workbench", "enderchest", "feed", "anvil", "stonecutter", "loom", "near")) {
            registerCommand(command);
        }
        Bukkit.getPluginManager().registerEvents(this, this);
        startParticleTask();
        for (Player player : Bukkit.getOnlinePlayers()) {
            applyScale(player);
        }
        getLogger().info("FlopiaPerks 2.1.0 enabled.");
    }

    private void registerCommand(String name) {
        if (getCommand(name) != null) {
            getCommand(name).setExecutor(this);
            getCommand(name).setTabCompleter(this);
        } else {
            getLogger().severe("Command '" + name + "' is missing from plugin.yml!");
        }
    }

    @Override
    public void onDisable() {
        if (particleTask != null) particleTask.cancel();
        for (Player player : Bukkit.getOnlinePlayers()) {
            ShulkerSession session = shulkerSessions.get(player.getUniqueId());
            if (session != null) saveShulkerSession(player, session, true);
        }
        shulkerSessions.clear();
        savePlayerData();
    }

    private void loadPlayerData() {
        playersFile = new File(getDataFolder(), "players.yml");
        if (!playersFile.exists()) {
            try {
                getDataFolder().mkdirs();
                playersFile.createNewFile();
            } catch (IOException exception) {
                getLogger().severe("Could not create players.yml: " + exception.getMessage());
            }
        }
        playersYaml = YamlConfiguration.loadConfiguration(playersFile);
        for (String key : playersYaml.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                PlayerSettings data = new PlayerSettings();
                data.scale = playersYaml.getDouble(key + ".scale", 1.0);
                data.particlesEnabled = playersYaml.getBoolean(key + ".particles.enabled", false);
                data.particleType = playersYaml.getString(key + ".particles.type", "HEART");
                if (!ALL_PARTICLES.contains(data.particleType)) data.particleType = "HEART";
                settings.put(uuid, data);
            } catch (IllegalArgumentException ignored) {
                getLogger().warning("Ignoring invalid player UUID in players.yml: " + key);
            }
        }
    }

    private void savePlayerData() {
        if (playersYaml == null) return;
        for (Map.Entry<UUID, PlayerSettings> entry : settings.entrySet()) {
            String path = entry.getKey().toString();
            PlayerSettings data = entry.getValue();
            playersYaml.set(path + ".scale", data.scale);
            playersYaml.set(path + ".particles.enabled", data.particlesEnabled);
            playersYaml.set(path + ".particles.type", data.particleType);
        }
        try {
            playersYaml.save(playersFile);
        } catch (IOException exception) {
            getLogger().severe("Could not save players.yml: " + exception.getMessage());
        }
    }

    private PlayerSettings getSettings(Player player) {
        return settings.computeIfAbsent(player.getUniqueId(), ignored -> new PlayerSettings());
    }

    private boolean hasVip(Player player) {
        return player.hasPermission(VIP) || player.hasPermission(VIP_PLUS);
    }

    private boolean hasVipPlus(Player player) {
        return player.hasPermission(VIP_PLUS);
    }

    private boolean requireVip(Player player) {
        if (hasVip(player)) return true;
        message(player, "no-permission");
        return false;
    }

    private boolean requireVipPlus(Player player) {
        if (hasVipPlus(player)) return true;
        message(player, "no-permission");
        return false;
    }

    private void applyScale(Player player) {
        PlayerSettings data = getSettings(player);
        try {
            Attribute scaleAttribute = Registry.ATTRIBUTE.get(NamespacedKey.minecraft("scale"));
            if (scaleAttribute == null) return;
            AttributeInstance instance = player.getAttribute(scaleAttribute);
            if (instance != null) instance.setBaseValue(hasVip(player) ? data.scale : 1.0);
        } catch (IllegalArgumentException exception) {
            getLogger().warning("This Paper API does not expose Attribute.SCALE; player scale could not be applied.");
        }
    }

    private double minScale(Player player) {
        return getConfig().getDouble(hasVipPlus(player) ? "scale.vipplus.min" : "scale.vip.min", hasVipPlus(player) ? 0.6 : 0.8);
    }

    private double maxScale(Player player) {
        return getConfig().getDouble(hasVipPlus(player) ? "scale.vipplus.max" : "scale.vip.max", hasVipPlus(player) ? 1.3 : 1.2);
    }

    private void setScale(Player player, double scale) {
        PlayerSettings data = getSettings(player);
        data.scale = scale;
        applyScale(player);
        savePlayerData();
    }

    private void startParticleTask() {
        if (particleTask != null) particleTask.cancel();
        long interval = Math.max(1L, getConfig().getLong("particles.interval-ticks", 8L));
        particleTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            int count = Math.max(1, getConfig().getInt("particles.count", 2));
            double radius = Math.max(1.0, getConfig().getDouble("particles.view-radius", 32.0));
            double yOffset = getConfig().getDouble("particles.vertical-offset", 0.9);
            double radiusSquared = radius * radius;
            for (Player subject : Bukkit.getOnlinePlayers()) {
                PlayerSettings data = getSettings(subject);
                if (!data.particlesEnabled || !ALL_PARTICLES.contains(data.particleType)) continue;
                Particle particle;
                try {
                    particle = Particle.valueOf(data.particleType);
                } catch (IllegalArgumentException ignored) {
                    continue;
                }
                Location location = subject.getLocation().add(0, yOffset, 0);
                for (Player viewer : subject.getWorld().getPlayers()) {
                    if (viewer.getUniqueId().equals(subject.getUniqueId())) continue;
                    if (viewer.getLocation().distanceSquared(location) > radiusSquared) continue;
                    spawnParticle(viewer, particle, location, count);
                }
            }
        }, 1L, interval);
    }

    private void spawnParticle(Player viewer, Particle particle, Location location, int count) {
        // DRAGON_BREATH requires a Float data value in the modern Particle API.
        if (particle == Particle.DRAGON_BREATH) {
            viewer.spawnParticle(particle, location, count, 0.22, 0.28, 0.22, 0.01, 1.0f);
        } else {
            viewer.spawnParticle(particle, location, count, 0.22, 0.28, 0.22, 0.01);
        }
    }

    private void message(CommandSender sender, String key) {
        String prefix = getConfig().getString("messages.prefix", "&8[&dFlopiaPerks&8] &r");
        String body = getConfig().getString("messages." + key, "&cMissing message: " + key);
        sender.sendMessage(color(prefix + body));
    }

    private void send(CommandSender sender, String text) {
        sender.sendMessage(color(getConfig().getString("messages.prefix", "&8[&dFlopiaPerks&8] &r") + text));
    }

    private String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    private boolean playerOnly(CommandSender sender) {
        if (sender instanceof Player) return true;
        message(sender, "player-only");
        return false;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("perksadmin")) return handleAdmin(sender, args);
        if (name.equals("perks")) return handlePerks(sender, args);
        if (!playerOnly(sender)) return true;
        Player player = (Player) sender;
        switch (name) {
            case "hat" -> doHat(player);
            case "workbench" -> { if (requireVip(player)) player.openWorkbench(null, true); }
            case "enderchest" -> { if (requireVipPlus(player)) player.openInventory(player.getEnderChest()); }
            case "feed" -> { if (requireVipPlus(player)) { player.setFoodLevel(20); player.setSaturation(20f); send(player, "&aГолод восстановлен."); } }
            case "anvil" -> { if (requireVipPlus(player)) player.openAnvil(null, true); }
            case "stonecutter" -> { if (requireVipPlus(player)) player.openStonecutter(null, true); }
            case "loom" -> { if (requireVipPlus(player)) player.openLoom(null, true); }
            case "near" -> { if (requireVipPlus(player)) showNearby(player); }
            default -> { return false; }
        }
        return true;
    }

    private boolean handlePerks(CommandSender sender, String[] args) {
        if (!playerOnly(sender)) return true;
        Player player = (Player) sender;
        if (args.length == 0) {
            send(player, "&dFlopiaPerks &7— команды: &f/perks status, /perks scale, /perks particles");
            return true;
        }
        if (args[0].equalsIgnoreCase("status")) {
            if (!requireVip(player)) return true;
            PlayerSettings data = getSettings(player);
            send(player, "&7Привилегия: " + (hasVipPlus(player) ? "&dVIP+" : "&aVIP")
                    + "&7 | Размер: &f" + data.scale + "&7 | Частицы: "
                    + (data.particlesEnabled ? "&aвключены" : "&cвыключены") + "&7 | Тип: &f" + data.particleType);
            return true;
        }
        if (args[0].equalsIgnoreCase("scale")) {
            if (!requireVip(player)) return true;
            if (args.length == 2 && args[1].equalsIgnoreCase("reset")) {
                setScale(player, 1.0);
                message(player, "scale-reset");
                return true;
            }
            if (args.length != 2) {
                send(player, "&cИспользование: /perks scale <число|reset>");
                return true;
            }
            try {
                double value = Double.parseDouble(args[1]);
                if (!Double.isFinite(value) || value < minScale(player) || value > maxScale(player)) {
                    send(player, "&cДопустимый размер: " + minScale(player) + "–" + maxScale(player));
                    return true;
                }
                setScale(player, value);
                send(player, getConfig().getString("messages.scale-set", "&aРазмер установлен: &f{scale}").replace("{scale}", String.valueOf(value)));
            } catch (NumberFormatException exception) {
                message(player, "invalid-number");
            }
            return true;
        }
        if (args[0].equalsIgnoreCase("particles")) {
            if (!requireVip(player)) return true;
            PlayerSettings data = getSettings(player);
            if (args.length == 2 && args[1].equalsIgnoreCase("on")) {
                data.particlesEnabled = true;
                savePlayerData();
                message(player, "particles-on");
                return true;
            }
            if (args.length == 2 && args[1].equalsIgnoreCase("off")) {
                data.particlesEnabled = false;
                savePlayerData();
                message(player, "particles-off");
                return true;
            }
            if (args.length == 3 && args[1].equalsIgnoreCase("type")) {
                String type = args[2].toUpperCase(Locale.ROOT);
                List<String> allowed = hasVipPlus(player) ? ALL_PARTICLES : VIP_PARTICLES;
                if (!allowed.contains(type)) {
                    message(player, "invalid-particle");
                    return true;
                }
                try {
                    Particle.valueOf(type);
                } catch (IllegalArgumentException exception) {
                    send(player, "&cЭтот тип частиц не поддерживается текущей версией сервера.");
                    return true;
                }
                data.particleType = type;
                savePlayerData();
                send(player, "&aВыбран тип частиц: &f" + type);
                return true;
            }
            send(player, "&cИспользование: /perks particles <on|off|type <тип>>");
            return true;
        }
        send(player, "&cНеизвестная команда. Используй /perks.");
        return true;
    }

    private boolean handleAdmin(CommandSender sender, String[] args) {
        if (!sender.hasPermission(ADMIN)) {
            message(sender, "no-permission");
            return true;
        }
        if (args.length == 0) {
            send(sender, "&cИспользование: /perksadmin <reload|reset|setscale|info>");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                reloadConfig();
                startParticleTask();
                send(sender, "&aКонфигурация перезагружена.");
            }
            case "reset" -> {
                if (args.length < 2) { send(sender, "&c/perksadmin reset <игрок>"); return true; }
                Player target = Bukkit.getPlayerExact(args[1]);
                UUID uuid = target != null ? target.getUniqueId() : Bukkit.getOfflinePlayer(args[1]).getUniqueId();
                settings.remove(uuid);
                if (target != null) applyScale(target);
                savePlayerData();
                send(sender, "&aНастройки игрока сброшены.");
            }
            case "setscale" -> {
                if (args.length < 3) { send(sender, "&c/perksadmin setscale <игрок> <число>"); return true; }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) { send(sender, "&cИгрок должен быть онлайн."); return true; }
                try {
                    double value = Double.parseDouble(args[2]);
                    if (!Double.isFinite(value) || value < 0.1 || value > 5.0) { send(sender, "&cРазмер должен быть от 0.1 до 5.0."); return true; }
                    setScale(target, value);
                    send(sender, "&aРазмер игрока установлен.");
                } catch (NumberFormatException exception) { message(sender, "invalid-number"); }
            }
            case "info" -> {
                if (args.length < 2) { send(sender, "&c/perksadmin info <игрок>"); return true; }
                Player target = Bukkit.getPlayerExact(args[1]);
                UUID uuid = target != null ? target.getUniqueId() : Bukkit.getOfflinePlayer(args[1]).getUniqueId();
                PlayerSettings data = settings.getOrDefault(uuid, new PlayerSettings());
                send(sender, "&f" + args[1] + " &7| scale=" + data.scale + " | particles=" + data.particlesEnabled + " | type=" + data.particleType);
            }
            default -> send(sender, "&cНеизвестная команда администратора.");
        }
        return true;
    }

    private void doHat(Player player) {
        if (!requireVip(player)) return;
        PlayerInventory inventory = player.getInventory();
        ItemStack held = inventory.getItemInMainHand();
        if (held.getType().isAir()) { send(player, "&cДержи предмет в основной руке."); return; }
        ItemStack oldHelmet = inventory.getHelmet();
        ItemStack hat = held.clone();
        hat.setAmount(1);
        inventory.setHelmet(hat);
        if (held.getAmount() > 1) {
            held.setAmount(held.getAmount() - 1);
            inventory.setItemInMainHand(held);
            if (oldHelmet != null && !oldHelmet.getType().isAir()) {
                Map<Integer, ItemStack> leftovers = inventory.addItem(oldHelmet);
                for (ItemStack leftover : leftovers.values()) player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
        } else {
            inventory.setItemInMainHand(oldHelmet == null ? new ItemStack(Material.AIR) : oldHelmet);
        }
        send(player, "&aПредмет надет на голову.");
    }

    private void showNearby(Player player) {
        double radius = getConfig().getDouble("near.radius", 200.0);
        double maxDistanceSquared = radius * radius;
        List<Map.Entry<Player, Double>> nearby = new ArrayList<>();
        for (Player target : player.getWorld().getPlayers()) {
            if (target.equals(player) || !player.canSee(target)) continue;
            double distanceSquared = player.getLocation().distanceSquared(target.getLocation());
            if (distanceSquared <= maxDistanceSquared) nearby.add(Map.entry(target, Math.sqrt(distanceSquared)));
        }
        nearby.sort(Comparator.comparingDouble(Map.Entry::getValue));
        if (nearby.isEmpty()) { message(player, "no-nearby"); return; }
        send(player, "&dИгроки поблизости:");
        for (Map.Entry<Player, Double> entry : nearby) {
            send(player, "&7- &f" + entry.getKey().getName() + " &8(&d" + Math.round(entry.getValue()) + " блоков&8)");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (item == null) return;
        if (item.getType() == Material.ENDER_CHEST && hasVip(player)) {
            event.setCancelled(true);
            player.openInventory(player.getEnderChest());
            return;
        }
        if (isShulker(item.getType()) && hasVipPlus(player)) {
            event.setCancelled(true);
            openPortableShulker(player, item);
        }
    }

    private boolean isShulker(Material material) {
        return material.name().endsWith("_SHULKER_BOX") || material == Material.SHULKER_BOX;
    }

    private void openPortableShulker(Player player, ItemStack item) {
        UUID uuid = player.getUniqueId();
        if (shulkerSessions.containsKey(uuid)) {
            send(player, "&cУ тебя уже открыт переносной шалкер.");
            return;
        }
        if (!(item.getItemMeta() instanceof BlockStateMeta meta) || !(meta.getBlockState() instanceof ShulkerBox box)) {
            send(player, "&cНе удалось прочитать содержимое шалкера.");
            return;
        }
        PortableShulkerHolder holder = new PortableShulkerHolder(uuid);
        Inventory inventory = Bukkit.createInventory(holder, 27, color("&5Переносной шалкер"));
        holder.inventory = inventory;
        inventory.setContents(box.getInventory().getContents());
        int heldSlot = player.getInventory().getHeldItemSlot();
        ShulkerSession session = new ShulkerSession(heldSlot, item.clone(), inventory);
        shulkerSessions.put(uuid, session);
        player.openInventory(inventory);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof PortableShulkerHolder holder)) return;
        ShulkerSession session = shulkerSessions.get(holder.owner);
        if (session == null) { event.setCancelled(true); return; }
        if (event.getClickedInventory() instanceof PlayerInventory && event.getSlot() == session.heldSlot) {
            event.setCancelled(true);
            return;
        }
        if (event.getClick().name().contains("NUMBER_KEY") && event.getHotbarButton() == session.heldSlot) {
            event.setCancelled(true);
            return;
        }
        ItemStack cursor = event.getCursor();
        ItemStack current = event.getCurrentItem();
        if ((event.getRawSlot() < top.getSize() && cursor != null && isShulker(cursor.getType()))
                || (event.getRawSlot() < top.getSize() && current != null && isShulker(current.getType()))
                || (event.isShiftClick() && current != null && isShulker(current.getType()))) {
            event.setCancelled(true);
            return;
        }
        // Persist the container after Bukkit applies this click, so normal server saves
        // retain recent edits even if the player disconnects shortly afterwards.
        Player player = (Player) event.getWhoClicked();
        Bukkit.getScheduler().runTask(this, () -> {
            ShulkerSession active = shulkerSessions.get(holder.owner);
            if (active != null && player.isOnline()) persistShulkerItem(player, active);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof PortableShulkerHolder holder)) return;
        ShulkerSession session = shulkerSessions.get(holder.owner);
        if (session == null) { event.setCancelled(true); return; }
        int lockedRawSlot = event.getView().getTopInventory().getSize() + session.heldSlot;
        if (event.getRawSlots().contains(lockedRawSlot) || (event.getRawSlots().stream().anyMatch(slot -> slot < event.getView().getTopInventory().getSize())
                && event.getOldCursor() != null && isShulker(event.getOldCursor().getType()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (shulkerSessions.containsKey(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (shulkerSessions.containsKey(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof PortableShulkerHolder holder)) return;
        if (!(event.getPlayer() instanceof Player player)) return;
        ShulkerSession session = shulkerSessions.remove(holder.owner);
        if (session != null) saveShulkerSession(player, session, false);
    }

    private void persistShulkerItem(Player player, ShulkerSession session) {
        ItemStack item = session.originalItem.clone();
        if (item.getItemMeta() instanceof BlockStateMeta meta && meta.getBlockState() instanceof ShulkerBox box) {
            box.getInventory().setContents(session.inventory.getContents());
            meta.setBlockState(box);
            item.setItemMeta(meta);
            session.originalItem = item.clone();
            player.getInventory().setItem(session.heldSlot, item);
        }
    }

    private void saveShulkerSession(Player player, ShulkerSession session, boolean forceRestore) {
        persistShulkerItem(player, session);
        ItemStack item = session.originalItem.clone();
        PlayerInventory inventory = player.getInventory();
        ItemStack current = inventory.getItem(session.heldSlot);
        if (forceRestore || current == null || current.getType().isAir() || current.isSimilar(session.originalItem)) {
            inventory.setItem(session.heldSlot, item);
        } else {
            Map<Integer, ItemStack> leftovers = inventory.addItem(item);
            for (ItemStack leftover : leftovers.values()) player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        ShulkerSession session = shulkerSessions.remove(event.getPlayer().getUniqueId());
        if (session != null) saveShulkerSession(event.getPlayer(), session, true);
        savePlayerData();
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        ShulkerSession session = shulkerSessions.remove(event.getEntity().getUniqueId());
        if (session != null) saveShulkerSession(event.getEntity(), session, true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTask(this, () -> applyScale(event.getPlayer()));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("perks")) {
            if (args.length == 1) return filter(List.of("status", "scale", "particles"), args[0]);
            if (args.length == 2 && args[0].equalsIgnoreCase("scale")) return filter(List.of("reset"), args[1]);
            if (args.length == 2 && args[0].equalsIgnoreCase("particles")) return filter(List.of("on", "off", "type"), args[1]);
            if (args.length == 3 && args[0].equalsIgnoreCase("particles") && args[1].equalsIgnoreCase("type")) {
                return filter(sender.hasPermission(VIP_PLUS) ? ALL_PARTICLES : VIP_PARTICLES, args[2]);
            }
        }
        if (name.equals("perksadmin") && sender.hasPermission(ADMIN)) {
            if (args.length == 1) return filter(List.of("reload", "reset", "setscale", "info"), args[0]);
            if (args.length == 2 && List.of("reset", "setscale", "info").contains(args[0].toLowerCase(Locale.ROOT))) {
                return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[1]);
            }
        }
        return List.of();
    }

    private List<String> filter(List<String> values, String input) {
        String lower = input.toLowerCase(Locale.ROOT);
        return values.stream().filter(value -> value.toLowerCase(Locale.ROOT).startsWith(lower)).toList();
    }

    private static final class PlayerSettings {
        private double scale = 1.0;
        private boolean particlesEnabled;
        private String particleType = "HEART";
    }

    private static final class PortableShulkerHolder implements InventoryHolder {
        private final UUID owner;
        private Inventory inventory;
        private PortableShulkerHolder(UUID owner) { this.owner = owner; }
        @Override public Inventory getInventory() { return inventory; }
    }

    private static final class ShulkerSession {
        private final int heldSlot;
        private ItemStack originalItem;
        private final Inventory inventory;
        private ShulkerSession(int heldSlot, ItemStack originalItem, Inventory inventory) {
            this.heldSlot = heldSlot;
            this.originalItem = originalItem;
            this.inventory = inventory;
        }
    }
}
