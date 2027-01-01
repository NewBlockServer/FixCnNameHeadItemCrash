package newblock.fixCnNameHeadItemCrash;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.reflect.StructureModifier;
import com.destroystokyo.paper.profile.PlayerProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public final class FixCnNameHeadItemCrash extends JavaPlugin {
    private ProtocolManager protocolManager;
    private volatile boolean globalDebug = false;
    private final ConcurrentHashMap<UUID, Boolean> playerDebugMap = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        protocolManager = ProtocolLibrary.getProtocolManager();

        PacketType windowItemsType = PacketType.Play.Server.WINDOW_ITEMS;
        PacketType setSlotType = PacketType.Play.Server.SET_SLOT;
        PacketType setCursorItemType = findSupportedServerPacket("SET_CURSOR_ITEM");
        PacketType setPlayerInventoryType = findSupportedServerPacket("SET_PLAYER_INVENTORY");

        List<PacketType> packetTypes = new ArrayList<>();
        if (windowItemsType.isSupported()) {
            packetTypes.add(windowItemsType);
        }
        if (setSlotType.isSupported()) {
            packetTypes.add(setSlotType);
        }
        if (setCursorItemType != null) {
            packetTypes.add(setCursorItemType);
        }
        if (setPlayerInventoryType != null) {
            packetTypes.add(setPlayerInventoryType);
        }

        if (packetTypes.isEmpty()) {
            getLogger().warning("未检测到受支持的背包数据包类型，未注册任何监听器。");
            return;
        }

        protocolManager.addPacketListener(new PacketAdapter(this, packetTypes) {
            @Override
            public void onPacketSending(PacketEvent event) {
                if (event.isPlayerTemporary()) {
                    return;
                }
                Player player = event.getPlayer();
                if (player == null) {
                    return;
                }
                UUID uuid = player.getUniqueId();
                String viewerName = player.getName();
                boolean debug = globalDebug || Boolean.TRUE.equals(playerDebugMap.get(uuid));
                PacketType packetType = event.getPacketType();
                PacketContainer packet = event.getPacket();

                try {
                    if (debug) {
                        getLogger().info("捕获包: " + packetType + " 玩家: " + viewerName);
                    }

                    if (packetType.equals(windowItemsType)) {
                        handleWindowItems(packet, viewerName, debug);
                    } else if (packetType.equals(setSlotType)
                            || packetType.equals(setCursorItemType)
                            || packetType.equals(setPlayerInventoryType)) {
                        handleSingleItemPacket(packet, packetType, viewerName, debug);
                    }
                } catch (Exception e) {
                    getLogger().log(Level.WARNING, "处理数据包 " + packetType + " 时捕获异常", e);
                }
            }
        });

        getLogger().info("FixCnNameHeadItemCrash 已启动，监听数据包: " + packetTypes);
    }

    private void handleWindowItems(PacketContainer packet, String viewerName, boolean debug) {
        boolean listHandled = false;
        try {
            StructureModifier<List<ItemStack>> listModifier = packet.getItemListModifier();
            if (listModifier.size() > 0) {
                List<ItemStack> itemList = listModifier.read(0);
                if (debug) {
                    getLogger().info("WINDOW_ITEMS: 使用 getItemListModifier 读取，结果 = " +
                            (itemList == null ? "null" : "size=" + itemList.size()));
                }
                if (itemList != null) {
                    List<ItemStack> updatedList = null;
                    for (int i = 0; i < itemList.size(); i++) {
                        ItemStack item = itemList.get(i);
                        ItemStack sanitized = sanitizeSkullItem(item, "WINDOW_ITEMS 槽位 " + i, viewerName, debug);
                        if (sanitized != null) {
                            if (updatedList == null) {
                                updatedList = new ArrayList<>(itemList);
                            }
                            updatedList.set(i, sanitized);
                        }
                    }
                    if (updatedList != null) {
                        try {
                            listModifier.write(0, updatedList);
                            if (debug) {
                                getLogger().info("WINDOW_ITEMS: List 写回完成");
                            }
                        } catch (Exception e) {
                            getLogger().warning("WINDOW_ITEMS: List 写回失败: " + e.getMessage());
                        }
                    }
                    listHandled = true;
                }
            }
        } catch (Exception e) {
            if (debug) {
                getLogger().info("WINDOW_ITEMS: List 读取失败: " + e.getMessage());
            }
        }

        if (!listHandled) {
            try {
                StructureModifier<ItemStack[]> arrayModifier = packet.getItemArrayModifier();
                if (arrayModifier.size() > 0) {
                    ItemStack[] items = arrayModifier.read(0);
                    if (debug) {
                        getLogger().info("WINDOW_ITEMS: 使用 getItemArrayModifier 读取，长度 = " +
                                (items == null ? "null" : items.length));
                    }
                    if (items != null && items.length > 0) {
                        ItemStack[] updatedItems = null;
                        for (int i = 0; i < items.length; i++) {
                            ItemStack item = items[i];
                            ItemStack sanitized = sanitizeSkullItem(item, "WINDOW_ITEMS 槽位 " + i, viewerName, debug);
                            if (sanitized != null) {
                                if (updatedItems == null) {
                                    updatedItems = items.clone();
                                }
                                updatedItems[i] = sanitized;
                            }
                        }
                        if (updatedItems != null) {
                            try {
                                arrayModifier.write(0, updatedItems);
                                if (debug) {
                                    getLogger().info("WINDOW_ITEMS: 数组写回完成");
                                }
                            } catch (Exception e) {
                                getLogger().warning("WINDOW_ITEMS: 数组写回失败: " + e.getMessage());
                            }
                        }
                    }
                }
            } catch (Exception e) {
                if (debug) {
                    getLogger().info("WINDOW_ITEMS: 数组读取失败: " + e.getMessage());
                }
            }
        }

        // 同时处理 WINDOW_ITEMS 中携带的 carriedItem（光标物品）
        try {
            StructureModifier<ItemStack> itemModifier = packet.getItemModifier();
            if (itemModifier.size() > 0) {
                ItemStack carriedItem = itemModifier.read(0);
                ItemStack sanitizedCarried = sanitizeSkullItem(carriedItem, "WINDOW_ITEMS carriedItem", viewerName, debug);
                if (sanitizedCarried != null) {
                    itemModifier.write(0, sanitizedCarried);
                    if (debug) {
                        getLogger().info("WINDOW_ITEMS: carriedItem 写回完成");
                    }
                }
            }
        } catch (Exception e) {
            if (debug) {
                getLogger().info("WINDOW_ITEMS: carriedItem 读取/写回失败: " + e.getMessage());
            }
        }
    }

    private void handleSingleItemPacket(PacketContainer packet, PacketType packetType, String viewerName, boolean debug) {
        String context = packetType.name();
        if (packetType.equals(PacketType.Play.Server.SET_SLOT)) {
            int slotIndex = -1;
            try {
                StructureModifier<Integer> integers = packet.getIntegers();
                if (integers.size() >= 3) {
                    slotIndex = integers.read(2);
                } else if (integers.size() >= 2) {
                    slotIndex = integers.read(1);
                }
            } catch (Exception ignored) {
                slotIndex = -1;
            }
            context = "SET_SLOT 槽位 " + slotIndex;
        }

        StructureModifier<ItemStack> itemModifier = packet.getItemModifier();
        if (itemModifier.size() == 0) {
            return;
        }

        ItemStack item;
        try {
            item = itemModifier.read(0);
        } catch (Exception e) {
            if (debug) {
                getLogger().info(context + ": 无法读取 item，跳过。");
            }
            return;
        }

        ItemStack sanitized = sanitizeSkullItem(item, context, viewerName, debug);
        if (sanitized != null) {
            try {
                itemModifier.write(0, sanitized);
                if (debug) {
                    getLogger().info(context + ": 已写回处理后的头颅物品");
                }
            } catch (Exception e) {
                getLogger().warning(context + ": 写回 item 失败: " + e.getMessage());
            }
        }
    }

    private ItemStack sanitizeSkullItem(ItemStack item, String context, String viewerName, boolean debug) {
        if (item == null || item.getType() != Material.PLAYER_HEAD) {
            return null;
        }

        ItemMeta meta = item.getItemMeta();
        if (!(meta instanceof SkullMeta skullMeta)) {
            if (debug) {
                getLogger().info(context + " 虽为 PLAYER_HEAD 但 meta 不是 SkullMeta，跳过。");
            }
            return null;
        }

        String displayName = "";
        if (debug) {
            Component nameComponent = skullMeta.displayName();
            if (nameComponent != null) {
                displayName = PlainTextComponentSerializer.plainText().serialize(nameComponent);
            }
            getLogger().info(context + " 头颅 名称: \"" + displayName + "\"");
        }

        String ownerName = resolveOwnerName(skullMeta);
        if (debug) {
            getLogger().info(context + " 拥有者: " + (ownerName != null ? ownerName : "null"));
        }

        // 只有头颅存在 profile / 拥有者名称且包含非 ASCII 字符（如中文）时才清理
        if (ownerName == null || ownerName.isEmpty() || ownerName.matches("[\\x00-\\x7F]*")) {
            if (debug) {
                getLogger().info(context + " 跳过: 无拥有者或拥有者名为纯 ASCII");
            }
            return null;
        }

        // 复制 ItemStack 与 SkullMeta，避免在 Folia 下跨线程原地修改服务器持有的对象
        ItemStack sanitized = item.clone();
        SkullMeta newMeta = (SkullMeta) skullMeta.clone();
        newMeta.setPlayerProfile(null);
        newMeta.setOwningPlayer(null);
        try {
            newMeta.setOwnerProfile(null);
        } catch (NoSuchMethodError ignored) {
            // older API fallback
        }
        sanitized.setItemMeta(newMeta);

        if (debug) {
            getLogger().info(context + " 已清理中文 profile 头颅 原名: \"" + displayName + "\" 原拥有者: \"" +
                    ownerName + "\" 玩家: " + viewerName);
        }
        return sanitized;
    }

    private String resolveOwnerName(SkullMeta skullMeta) {
        try {
            PlayerProfile paperProfile = skullMeta.getPlayerProfile();
            if (paperProfile != null) {
                String name = paperProfile.getName();
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (NoSuchMethodError ignored) {
            // non-Paper API fallback
        }

        try {
            org.bukkit.profile.PlayerProfile ownerProfile = skullMeta.getOwnerProfile();
            if (ownerProfile != null) {
                String name = ownerProfile.getName();
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (NoSuchMethodError ignored) {
            // older API fallback
        }

        OfflinePlayer owningPlayer = skullMeta.getOwningPlayer();
        if (owningPlayer != null) {
            String name = owningPlayer.getName();
            if (name != null && !name.isEmpty()) {
                return name;
            }
        }
        return null;
    }

    private PacketType findSupportedServerPacket(String packetName) {
        for (PacketType type : PacketType.Play.Server.getInstance().values()) {
            if (packetName.equals(type.name()) && type.isSupported()) {
                return type;
            }
        }
        return null;
    }

    @Override
    public void onDisable() {
        if (protocolManager != null) {
            protocolManager.removePacketListeners(this);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("fixcnnameheadeitemcrash")) {
            if (args.length >= 1 && args[0].equalsIgnoreCase("debug")) {
                if (sender.hasPermission("fixcnnameheadeitemcrash.debug")) {
                    globalDebug = !globalDebug;
                    sender.sendMessage("§b[FixCnNameHeadItemCrash] §f全局调试模式已 " + (globalDebug ? "§a开启" : "§c关闭"));
                    return true;
                } else {
                    sender.sendMessage("§c你没有权限: fixcnnameheadeitemcrash.debug");
                    return true;
                }
            }
            sender.sendMessage("§e用法: /fixcnnameheadeitemcrash debug");
            return true;
        }
        return false;
    }
}
