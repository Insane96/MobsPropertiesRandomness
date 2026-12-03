package insane96mcp.mobspropertiesrandomness.data.json.property;

import com.google.gson.*;
import com.google.gson.annotations.JsonAdapter;
import insane96mcp.insanelib.module.base.Wetness;
import insane96mcp.mobspropertiesrandomness.data.json.condition.MPRCondition;
import insane96mcp.mobspropertiesrandomness.data.json.util.modifiable.MPRRange;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;
import java.lang.reflect.Type;
import java.util.List;

@JsonAdapter(MPRWetnessProperty.Serializer.class)
public class MPRWetnessProperty extends MPRProperty {
    /** If null, the duration in InsaneLib's config is used */
    @Nullable
    public MPRRange secondsWet;
    public boolean additive;

    public MPRWetnessProperty(@Nullable MPRRange secondsWet, boolean additive, List<MPRCondition> conditions) {
        super(conditions);
        this.secondsWet = secondsWet;
        this.additive = additive;
    }

    @Override
    public boolean apply(LivingEntity living) {
        double seconds = this.secondsWet == null ? Wetness.duration : this.secondsWet.getDoubleBetween(living);
        int wetTicks = (int) (seconds * 20);
        if (this.additive)
            wetTicks += Wetness.getTicks(living);
        Wetness.setTicks(living, wetTicks);
        return true;
    }

    public static class Serializer implements JsonDeserializer<MPRWetnessProperty>, JsonSerializer<MPRWetnessProperty> {
        @Override
        public MPRWetnessProperty deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
            JsonObject jObject = json.getAsJsonObject();

            return new MPRWetnessProperty(GsonHelper.getAsObject(jObject, "seconds_wet", null, context, MPRRange.class), GsonHelper.getAsBoolean(jObject, "additive", false), MPRCondition.deserializeConditions(jObject, context));
        }

        @Override
        public JsonElement serialize(MPRWetnessProperty src, Type typeOfSrc, JsonSerializationContext context) {
            JsonObject jObject = new JsonObject();
            if (src.secondsWet != null)
                jObject.add("seconds_wet", context.serialize(src.secondsWet));
            if (src.additive)
                jObject.addProperty("additive", true);
            return src.endSerialization(jObject, context);
        }
    }

}
