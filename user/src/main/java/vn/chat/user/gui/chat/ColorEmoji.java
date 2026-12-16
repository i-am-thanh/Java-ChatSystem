package vn.chat.user.gui.chat;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.Image;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Bundled Twemoji 15.1.0 PNGs (CC BY 4.0); never contacts a CDN. */
public final class ColorEmoji {
    private ColorEmoji(){}
    private static final CompletableFuture<Map<String,Image>> IMAGES=CompletableFuture.supplyAsync(()->{
        Map<String,Image> images=new HashMap<>();
        try(var input=ColorEmoji.class.getResourceAsStream("/emoji/twemoji-15.1.0.zip")){
            if(input==null)throw new IllegalStateException("Missing bundled emoji images");
            try(var zip=new ZipInputStream(input)){ZipEntry entry;while((entry=zip.getNextEntry())!=null){if(entry.getName().endsWith(".png")){var image=ImageIO.read(zip);if(image!=null)images.put(entry.getName().replace(".png",""),image);}}}
        }catch(Exception e){throw new CompletionException(e);}
        return Map.copyOf(images);
    });
    private static final ConcurrentMap<String,Icon> SCALED=new ConcurrentHashMap<>();
    public static void preload(){IMAGES.join();}
    public static void whenReady(Runnable callback){IMAGES.thenRun(()->SwingUtilities.invokeLater(callback));}
    public static Icon icon(String unicode,int size){
        Map<String,Image> images=IMAGES.getNow(null);if(images==null)return null;
        String key=unicode.codePoints().filter(cp->cp!=0xfe0f||unicode.contains("\u200d")).mapToObj(Integer::toHexString).collect(java.util.stream.Collectors.joining("-"));
        Image image=images.get(key);if(image==null)image=images.get(key.replace("-fe0f",""));if(image==null)return null;
        Image found=image;return SCALED.computeIfAbsent(key+":"+size,k->new ImageIcon(found.getScaledInstance(size,size,Image.SCALE_SMOOTH)));
    }
}
