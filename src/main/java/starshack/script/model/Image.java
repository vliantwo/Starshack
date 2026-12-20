package starshack.script.model;

import starshack.script.ScriptDefaults;
import starshack.utility.NetworkUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Iterator;

public class Image {
    private static final int MAX_CACHED_IMAGES = 128;
    private static final long MAX_CACHED_IMAGE_PIXELS = 32L * 1024L * 1024L;
    private static final Map<String, BufferedImage> imageCache =
            Collections.synchronizedMap(new BoundedImageCache());

    private static final class BoundedImageCache extends LinkedHashMap<String, BufferedImage> {
        private long cachedPixels;

        BoundedImageCache() {
            super(16, 0.75f, true);
        }

        @Override
        public BufferedImage put(String key, BufferedImage value) {
            BufferedImage previous = super.put(key, value);
            if (previous != null) cachedPixels -= pixels(previous);
            cachedPixels += pixels(value);
            while (size() > MAX_CACHED_IMAGES || cachedPixels > MAX_CACHED_IMAGE_PIXELS) {
                Iterator<Map.Entry<String, BufferedImage>> iterator = entrySet().iterator();
                if (!iterator.hasNext()) break;
                Map.Entry<String, BufferedImage> eldest = iterator.next();
                cachedPixels -= pixels(eldest.getValue());
                iterator.remove();
            }
            return previous;
        }

        @Override
        public BufferedImage remove(Object key) {
            BufferedImage previous = super.remove(key);
            if (previous != null) cachedPixels -= pixels(previous);
            return previous;
        }

        @Override
        public void clear() {
            super.clear();
            cachedPixels = 0;
        }

        private static long pixels(BufferedImage image) {
            return (long) image.getWidth() * (long) image.getHeight();
        }
    }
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
