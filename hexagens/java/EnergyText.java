package net.kyaulabs.hexagens.energy;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/** These pinned Fabric ports expose the same whole-unit balance through EnergyStorage. */
public final class EnergyText {
    private static final Pattern UNIT = Pattern.compile("(?<![A-Za-z_:])([kKMGTP]?)(?:EU|FE|RF)(?![A-Za-z_])");
    public static String normalize(String value) {
        if (!value.contains("EU") && !value.contains("RF") && !value.contains("FE")) return value;
        String converted = UNIT.matcher(value.replace("RF/FE","E").replace("kilo-RF","kE")).replaceAll("$1E");
        return converted.replace("E/tick","E/t").replace("E per tick","E/t").replace("E/тик","E/t");
    }
    public static String translation(String key,String value) {
        if (!(key.startsWith("trashcans.") || key.startsWith("alaindustrial.") || key.contains(".alaindustrial.") || key.contains(".xnet.") || key.contains(".rftoolsbase.")
                || key.contains(".deepresonance.") || key.endsWith(".alaindustrial"))) return value;
        if (key.equals("tooltip.alaindustrial.fluxweave_solar_helmet.output"))
            return value.replace("EU/s","E/t").replace("EU/с","E/t").replace("EU ต่อวินาที","E/t");
        return normalize(value);
    }
    public static String perTick(int perSecond) {
        return BigDecimal.valueOf(perSecond).divide(BigDecimal.valueOf(20)).stripTrailingZeros().toPlainString();
    }
}
