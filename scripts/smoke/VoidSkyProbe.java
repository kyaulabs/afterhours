import java.io.File;
import javax.imageio.ImageIO;

/** Measure sky above the landing island in the two fixed smoke-test views. */
public final class VoidSkyProbe {
    public static void main(String[] files) throws Exception {
        boolean aboveHorizon = false, belowHorizon = false, broadFace = false;
        for (String file : files) {
            var image = ImageIO.read(new File(file));
            int samples = 0, black = 0, violet = 0, bright = 0;
            int[] row = new int[image.getWidth()];
            int[] verticalRun = new int[row.length], widestFace = new int[row.length];
            int flank = Math.max(3, row.length / 260);
            for (int y = 0; y < image.getHeight() * 0.73; y += 3) {
                image.getRGB(0, y, row.length, 1, row, 0, row.length);
                int ribbonRun = 0;
                for (int x = 0; x < row.length; x += 3) {
                    int rgb = row[x] & 0xffffff;
                    int r = rgb >> 16, g = rgb >> 8 & 255, b = rgb & 255;
                    if (b > r + 8 && r > g + 12 && b > 32) {
                        verticalRun[x] += 3;
                        widestFace[x] = Math.max(widestFace[x], verticalRun[x]);
                    } else verticalRun[x] = 0;
                    samples++;
                    if (rgb == 0) black++;
                    if (b > r && r > g && b > 12) {
                        violet++;
                        ribbonRun += 3;
                        // Count continuous ribbon, excluding isolated purple stars.
                        if (ribbonRun > row.length * 0.025) {
                            aboveHorizon |= y < image.getHeight() * 0.48;
                            belowHorizon |= y > image.getHeight() * 0.52;
                        }
                    } else ribbonRun = 0;
                    if (x >= flank && x + flank < row.length && Math.max(r, Math.max(g, b)) > 140
                            && (row[x - flank] & 0xffffff) == 0 && (row[x + flank] & 0xffffff) == 0) bright++;
                }
            }
            int broadColumns = 0;
            for (int x = 0; x < row.length; x += 3)
                if (widestFace[x] > image.getHeight() * 0.030) broadColumns += 3;
            broadFace |= broadColumns > row.length * 0.10;
            System.out.printf("%s: %.1f%% pure black, %.1f%% violet, %d bright star samples%n",
                    new File(file).getName(), 100.0 * black / samples, 100.0 * violet / samples, bright);
            if (black < samples * 0.84 || violet < samples * 0.001 || bright == 0)
                throw new IllegalStateException("Expected a black sky with a visible aurora and stars in " + file);
        }
        if (!aboveHorizon || !belowHorizon)
            throw new IllegalStateException("Level views must show the aurora on both sides of the horizon");
        if (!broadFace) throw new IllegalStateException("The luminous ribbon has collapsed to a thin line");
    }
}
