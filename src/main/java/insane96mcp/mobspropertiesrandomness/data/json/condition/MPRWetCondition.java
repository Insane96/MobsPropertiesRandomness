package insane96mcp.mobspropertiesrandomness.data.json.condition;

import com.google.gson.*;
import com.google.gson.annotations.JsonAdapter;
import insane96mcp.insanelib.module.base.Wetness;
import net.minecraft.world.entity.LivingEntity;

import java.lang.reflect.Type;

@JsonAdapter(MPRWetCondition.Serializer.class)
public class MPRWetCondition extends MPRCondition {
    public MPRWetCondition(boolean inverted) {
        super(inverted);
    }

    @Override
    protected boolean conditionCheck(LivingEntity living) {
        return Wetness.isWet(living);
    }

    public static class Serializer implements JsonDeserializer<MPRWetCondition>, JsonSerializer<MPRWetCondition> {
        @Override
        public MPRWetCondition deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
            JsonObject jObject = json.getAsJsonObject();
            return new MPRWetCondition(MPRCondition.deserializeInverted(jObject));
        }

        @Override
        public JsonElement serialize(MPRWetCondition src, Type typeOfSrc, JsonSerializationContext context) {
            return src.endSerialization(new JsonObject());
        }
    }
}
