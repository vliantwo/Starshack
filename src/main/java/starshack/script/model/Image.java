package starshack.script.model;

import starshack.script.ScriptDefaults;
import starshack.utility.NetworkUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class Image {
    private static final int MAX_CACHED_IMAGES = 128;
    private static final Map<String, BufferedImage> imageCache =
            Collections.synchronizedMap(new LinkedHashMap<String, BufferedImage>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) {
                    return size() > MAX_CACHED_IMAGES;
                }
            });
    public String url;
    public volatile BufferedImage bufferedImage;
    public volatile int height;
    public volatile int width;
    public int textureId;
    public boolean cached;

    public Image(String url, boolean cached) {
        this.textureId = -1;
        this.url = url;
        this.cached = cached;
        final BufferedImage cachedImage = cached ? imageCache.get(url) : null;
        if (cachedImage == null) {
            ScriptDefaults.client.async(() -> {
                BufferedImage newImage = NetworkUtils.getImageFromURL(url);
                if (newImage != null) {
                    this.bufferedImage = newImage;
                    this.height = newImage.getHeight();
                    this.width = newImage.getWidth();
                    if (cached) {
                        imageCache.put(url, newImage);
                    }
                }
            });
        } else {
            this.bufferedImage = cachedImage;
            this.height = cachedImage.getHeight();
            this.width = cachedImage.getWidth();
        }
    }

    public float[] getDimensions() {
        ScriptDefaults.assertMinecraftThread("Image.getDimensions");
        final int scaleFactor = new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor();
        return new float[]{this.width / scaleFactor, this.height / scaleFactor};
    }

    public boolean isLoaded() {
        return this.bufferedImage != null;
    }

    public static void clearCache() {
        imageCache.clear();
    }

    @Override
    public String toString() {
        return "Image(" + this.height + "," + this.width + "," + this.url + ")";
    }
}
