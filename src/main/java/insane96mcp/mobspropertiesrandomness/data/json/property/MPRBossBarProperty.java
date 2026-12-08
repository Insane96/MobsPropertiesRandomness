package insane96mcp.mobspropertiesrandomness.data.json.property;

import com.google.gson.*;
import com.google.gson.annotations.JsonAdapter;
import com.google.gson.annotations.SerializedName;
import insane96mcp.insanelib.core.ModNBTData;
import insane96mcp.mobspropertiesrandomness.MPR;
import insane96mcp.mobspropertiesrandomness.data.json.condition.MPRCondition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.bossevents.CustomBossEvent;
import net.minecraft.server.bossevents.CustomBossEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Type;
import java.util.*;
import java.util.stream.Collectors;

@JsonAdapter(MPRBossBarProperty.Serializer.class)
public class MPRBossBarProperty extends MPRProperty {
    public static final ResourceLocation BOSS_BAR_VISIBILITY_RANGE = MPR.id("boss_bar_visibility_range");
    public static final ResourceLocation BOSS_BAR_ID = MPR.id("boss_bar_uuid");

    /// Boss bars of the loaded entities that have one, so that ticking entities don't have to read their NBT to find out.
    /// Filled when the bar is created and when the entity joins a level, emptied when the entity leaves it.
    /// Weak keys, so entities that are discarded without leaving the level don't stay in memory. Server thread only.
    private static final Map<LivingEntity, CustomBossEvent> ACTIVE_BARS = new WeakHashMap<>();

    public BossEvent.BossBarColor color;
    public BossEvent.BossBarOverlay type;
    @SerializedName("darken_screen")
    public boolean darkenScreen;
    public int range;

    public MPRBossBarProperty(BossEvent.BossBarColor color, BossEvent.BossBarOverlay type, boolean darkenScreen, int range, List<MPRCondition> conditions) {
        super(conditions);
        this.color = color;
        this.type = type;
        this.darkenScreen = darkenScreen;
        this.range = range;
    }

    @Override
    public boolean apply(LivingEntity living) {
        if (living.getServer() == null
                || ModNBTData.contains(living, BOSS_BAR_ID))
            return false;
        MinecraftServer server = living.getServer();
        ResourceLocation bossBarId = MPR.id(living.getId() + "_" + living.getRandom().nextInt(Integer.MAX_VALUE));
        CustomBossEvent bossEvent = server.getCustomBossEvents().create(bossBarId, living.getDisplayName());
        bossEvent.setColor(this.color);
        bossEvent.setOverlay(this.type);
        bossEvent.setDarkenScreen(this.darkenScreen);
        ModNBTData.put(living, BOSS_BAR_ID, bossBarId.toString());
        ModNBTData.put(living, BOSS_BAR_VISIBILITY_RANGE, this.range);
        ACTIVE_BARS.put(living, bossEvent);
        updateVisibilityAndProgress(living, true);
        return true;
    }

    public static void removeBar(Entity entity) {
        if (entity.getServer() == null
                || !(entity instanceof LivingEntity living))
            return;
        CustomBossEvents customBossEvents = entity.getServer().getCustomBossEvents();
        CustomBossEvent bossEvent = ACTIVE_BARS.remove(living);
        //Fallback in case the entity is not tracked, so that the bar is never left in the world
        if (bossEvent == null)
            bossEvent = getBarFromNBT(living);
        if (bossEvent != null) {
            bossEvent.removeAllPlayers();
            customBossEvents.remove(bossEvent);
        }
    }

    public static void removeAllPlayers(Entity entity) {
        if (entity.getServer() == null
                || !(entity instanceof LivingEntity living))
            return;
        //The entity is unloaded or changing dimension: it's tracked again when it joins a level
        CustomBossEvent bossEvent = ACTIVE_BARS.remove(living);
        if (bossEvent != null)
            bossEvent.removeAllPlayers();
    }

    public static void removePlayer(Entity entity, Player player) {
        if (player.level().isClientSide
                || !(entity instanceof LivingEntity livingEntity)
                || !(player instanceof ServerPlayer serverPlayer))
            return;
        CustomBossEvent bossEvent = ACTIVE_BARS.get(livingEntity);
        if (bossEvent == null)
            return;
        bossEvent.removePlayer(serverPlayer);
    }

    /**
     *
     * @param ignoreTick if true, the visibility of the boss bar will be updated instantly, otherwise every 20 ticks and the progress will be updated instantly otherwise every 2 ticks
     */
    public static void updateVisibilityAndProgress(Entity entity, boolean ignoreTick) {
        if (!(entity instanceof LivingEntity living)
                || entity.level().isClientSide)
            return;
        if (ignoreTick || (entity.tickCount + entity.getId()) % 2 == 0) {
            CustomBossEvent bossBar = ACTIVE_BARS.get(living);
            if (bossBar == null)
                return;
            if (((entity.tickCount + entity.getId()) % 20 == 0 || ignoreTick)) {
                //The bar has been removed by other means (e.g. /bossbar remove)
                if (living.getServer().getCustomBossEvents().get(bossBar.getTextId()) != bossBar) {
                    ACTIVE_BARS.remove(living);
                    return;
                }
                int range = ModNBTData.get(entity, BOSS_BAR_VISIBILITY_RANGE, Integer.class);
                Set<ServerPlayer> inRange = entity.level().players()
                        .stream()
                        .filter(p -> p.distanceToSqr(entity) < range * range)
                        .map(p -> (ServerPlayer) p)
                        .collect(Collectors.toSet());
                new HashSet<>(bossBar.getPlayers()).stream()
                        .filter(p -> !inRange.contains(p))
                        .forEach(bossBar::removePlayer);
                inRange.stream()
                        .filter(p -> !bossBar.getPlayers().contains(p))
                        .forEach(bossBar::addPlayer);
                bossBar.setName(living.getDisplayName());
            }

            bossBar.setProgress(living.getHealth() / living.getMaxHealth());
        }
    }

    /**
     * Starts tracking the boss bar of an entity loaded from disk or changing dimension, if it has one
     */
    public static void onJoinLevel(LivingEntity living) {
        CustomBossEvent bossBar = getBarFromNBT(living);
        if (bossBar != null)
            ACTIVE_BARS.put(living, bossBar);
    }

    @Nullable
    private static CustomBossEvent getBarFromNBT(LivingEntity entity) {
        if (entity.getServer() == null)
            return null;
        String bossBarId = ModNBTData.get(entity, MPRBossBarProperty.BOSS_BAR_ID, String.class);
        if (bossBarId.isEmpty())
            return null;
        ResourceLocation bossBarIdLocation = ResourceLocation.parse(bossBarId);
        CustomBossEvents customBossEvents = entity.getServer().getCustomBossEvents();
        return customBossEvents.get(bossBarIdLocation);
    }

    public static class Serializer implements JsonDeserializer<MPRBossBarProperty>, JsonSerializer<MPRBossBarProperty> {
        @Override
        public MPRBossBarProperty deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
            JsonObject jObject = json.getAsJsonObject();
            BossEvent.BossBarColor color = GsonHelper.getAsObject(jObject, "color", context, BossEvent.BossBarColor.class);
            BossEvent.BossBarOverlay type = GsonHelper.getAsObject(jObject, "type", context, BossEvent.BossBarOverlay.class);
            boolean darkenScreen = GsonHelper.getAsBoolean(jObject, "darken_screen", false);
            int range = GsonHelper.getAsInt(jObject, "range", 48);
            return new MPRBossBarProperty(color, type, darkenScreen, range, MPRCondition.deserializeConditions(jObject, context));
        }

        @Override
        public JsonElement serialize(MPRBossBarProperty src, Type typeOfSrc, JsonSerializationContext context) {
            JsonObject jObject = new JsonObject();
            jObject.add("color", context.serialize(src.color));
            jObject.add("type", context.serialize(src.type));
            jObject.addProperty("darken_screen", src.darkenScreen);
            jObject.addProperty("range", src.range);
            return src.endSerialization(jObject, context);
        }
    }
}
