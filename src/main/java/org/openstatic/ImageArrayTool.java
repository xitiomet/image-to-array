package org.openstatic;

import java.awt.image.BufferedImage;
import java.awt.image.AffineTransformOp;
import java.awt.geom.AffineTransform;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.BufferedInputStream;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import javax.imageio.ImageIO;
import java.awt.Color;

import java.util.Base64;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.Locale;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.cli.*;
import org.apache.commons.io.FilenameUtils;

import net.ifok.image.image4j.codec.ico.ICOEncoder;
import com.github.gino0631.icns.*;

import com.github.weisj.jsvg.SVGDocument;
import com.github.weisj.jsvg.parser.LoaderContext;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.parser.resources.ResourcePolicy;
import com.github.weisj.jsvg.view.FloatSize;
import com.github.weisj.jsvg.view.ViewBox;

public class ImageArrayTool
{
    public static String sourceImageBaseName;
    public static String sourceImagePath;
    public static String sourceImageFileName;
    public static byte[] sourceData;
    public static BufferedImage sourceImage;
    // Set when the current input is an SVG so resizes can re-render it sharply
    public static SVGDocument sourceSVG;
    public static Set<GeoColor> sourcePalette;
    public static LinkedHashMap<GeoColor, String> ansiColors;
    
    private static GeoColor[][] convertTo2DArray(BufferedImage image)
    {
      int width = image.getWidth();
      int height = image.getHeight();
      GeoColor[][] result = new GeoColor[height][width];
      for (int row = 0; row < height; row++)
      {
         for (int col = 0; col < width; col++)
         {
            result[row][col] = new GeoColor(image.getRGB(col, row), true);
         }
      }
      return result;
    }
    
    private static BufferedImage applyPalette(BufferedImage image, Set<GeoColor> palette)
    {
        BufferedImage newImage = new BufferedImage(image.getWidth(), image.getHeight(), image.getType());
        int width = image.getWidth();
        int height = image.getHeight();
        for (int row = 0; row < height; row++)
        {
            for (int col = 0; col < width; col++)
            {
                //System.err.println("x=" + String.valueOf(col) + " y=" + String.valueOf(row));
                GeoColor oldColor = new GeoColor(image.getRGB(col, row));
                GeoColor newColor = oldColor.nearestColor(palette);
                if (newColor != null)
                {
                    newImage.setRGB(col, row, newColor.getRGB());
                }
            }
        }
        return newImage;
    }
    
    private static Set<GeoColor> getPalette(BufferedImage image)
    {
        int width = image.getWidth();
        int height = image.getHeight();
        HashSet<Integer> distinctColors = new HashSet<Integer>();
        for (int row = 0; row < height; row++)
        {
            for (int col = 0; col < width; col++)
            {
                distinctColors.add(Integer.valueOf(image.getRGB(col, row) | 0xFF000000));
            }
        }
        ArrayList<Integer> colors = new ArrayList<Integer>(distinctColors);
        colors.sort((a, b) -> { return Integer.compare(a.intValue(), b.intValue()); });
        LinkedHashSet<GeoColor> geoColors = new LinkedHashSet<GeoColor>();
        Iterator<Integer> colorsIterator = colors.iterator();
        while(colorsIterator.hasNext())
        {
            GeoColor pixel = new GeoColor(colorsIterator.next().intValue());
            geoColors.add(pixel);
        }
        return geoColors;
    }
    
    public static Set<GeoColor> reducePalette(Set<GeoColor> palette, int newSize)
    {
        int ps = palette.size();
        if (ps > newSize)
        {
            int m = Math.round(((float)ps) / ((float)newSize));
            int i = 0;
            LinkedHashSet<GeoColor> geoColors = new LinkedHashSet<GeoColor>();
            Iterator<GeoColor> colorsIterator = palette.iterator();
            while(colorsIterator.hasNext())
            {
                GeoColor nc = colorsIterator.next();
                if (i % m == 0)
                {
                    geoColors.add(nc);
                }
                i++;
            }
            return geoColors;
        } else {
            return palette;
        }
    }
    
    private static Set<GeoColor> getGeoColorSet(BufferedImage image, double distanceFilter)
    {
        LinkedHashSet<GeoColor> colors = new LinkedHashSet<GeoColor>();
        int width = image.getWidth();
        int height = image.getHeight();
        for (int row = 0; row < height; row++)
        {
            for (int col = 0; col < width; col++)
            {
                GeoColor pixel = new GeoColor(image.getRGB(col, row));
                GeoColor nearest = pixel.nearestColor(colors);
                
                if (nearest == null)
                {
                    colors.add(pixel);
                } else {
                    double d = nearest.distanceFrom(pixel);
                    if (d > distanceFilter)
                    {
                        colors.add(pixel);
                    }
                }
            }
        }
        ArrayList<GeoColor> geoColors = new ArrayList<GeoColor>(colors);
        geoColors.sort((a, b) -> { return a.getRGB() - b.getRGB(); });
        return new LinkedHashSet<GeoColor>(geoColors);
    }
    
    public static String getAnsiCodeFromRGB(GeoColor col)
    {        
        Set<GeoColor> colors = ImageArrayTool.ansiColors.keySet();
        GeoColor colour = col.nearestColor(colors);
        String name = ImageArrayTool.ansiColors.get(colour);
        return name;
    }

    public static String bufferedImageTypeName(int biType)
    {
        switch(biType)
        {
            case BufferedImage.TYPE_3BYTE_BGR:
                return "3BYTE_BGR";
            case BufferedImage.TYPE_4BYTE_ABGR:
                return "4BYTE_ABGR";
            case BufferedImage.TYPE_4BYTE_ABGR_PRE:
                return "4BYTE_ABGR_PRE";
            case BufferedImage.TYPE_BYTE_BINARY:
                return "BYTE_BINARY";
            case BufferedImage.TYPE_BYTE_GRAY:
                return "BYTE_GRAY";
            case BufferedImage.TYPE_BYTE_INDEXED:
                return "BYTE_INDEXED";
            case BufferedImage.TYPE_CUSTOM:
                return "CUSTOM";
            case BufferedImage.TYPE_INT_ARGB:
                return "INT_ARGB";
            case BufferedImage.TYPE_INT_ARGB_PRE:
                return "INT_ARGB_PRE";
            case BufferedImage.TYPE_INT_BGR:
                return "INT_BGR";
            case BufferedImage.TYPE_INT_RGB:
                return "INT_RGB";
            case BufferedImage.TYPE_USHORT_555_RGB:
                return "USHORT_555_RGB";
            case BufferedImage.TYPE_USHORT_565_RGB:
                return "USHORT_565_RGB";
            case BufferedImage.TYPE_USHORT_GRAY:
                return "USHORT_GRAY";
            default:
                return "UNKNOWN";
        }
    }
    
    
    // Parses a "WxH" size or a scale factor into a target {width, height}
    public static float[] targetSize(String amount, float o_w, float o_h)
    {
        if (amount.contains("x"))
        {
            String[] spl = amount.split("x");
            return new float[] { Float.valueOf(spl[0]).floatValue(), Float.valueOf(spl[1]).floatValue() };
        }
        float scale_to_float = Float.valueOf(amount).floatValue();
        return new float[] { o_w * scale_to_float, o_h * scale_to_float };
    }

    public static BufferedImage resizeImage(String amount, BufferedImage in_image)
    {
        float o_w = (float) in_image.getWidth();
        float o_h = (float) in_image.getHeight();
        float[] target = targetSize(amount, o_w, o_h);
        float w = target[0];
        float h = target[1];
        int iType = in_image.getType();
        if (in_image.getColorModel().hasAlpha())
        {
            if (iType != BufferedImage.TYPE_INT_ARGB && iType != BufferedImage.TYPE_4BYTE_ABGR)
                iType = BufferedImage.TYPE_INT_ARGB;
            //debugMessage("Alpha Channel Detected on Scaling");
            AffineTransform at = new AffineTransform();
            at.scale(w/o_w, h/o_h);
            AffineTransformOp scaleOp = new AffineTransformOp(at, AffineTransformOp.TYPE_BILINEAR);
            BufferedImage rgbi = new BufferedImage(in_image.getWidth(), in_image.getHeight(), iType);
            rgbi.createGraphics().drawImage(in_image, 0, 0, new Color(1f,1f,1f,0f), null);
            BufferedImage ri = new BufferedImage((int)w, (int)h, iType);
            scaleOp.filter(rgbi, ri);
            return ri;
        } else {
            AffineTransform at = new AffineTransform();
            at.scale(w/o_w, h/o_h);
            AffineTransformOp scaleOp = new AffineTransformOp(at, AffineTransformOp.TYPE_BILINEAR);
            BufferedImage rgbi = new BufferedImage(in_image.getWidth(), in_image.getHeight(), BufferedImage.TYPE_INT_RGB);
            rgbi.createGraphics().drawImage(in_image, 0, 0, Color.WHITE, null);
            BufferedImage ri = new BufferedImage((int)w, (int)h, BufferedImage.TYPE_INT_RGB);
            scaleOp.filter(rgbi, ri);
            return ri;
        }
    }
    
    // Produce Ascii art string of all the colors in the set
    public static String getColorStrip(Set<GeoColor> colors)
    {
        StringBuffer sb = new StringBuffer();
        Iterator<GeoColor> colorIterator = colors.iterator();
        int i = 0;
        while(colorIterator.hasNext())
        {
            GeoColor col = colorIterator.next();
            sb.append("\u001B[38;2;" + String.valueOf(col.getRed()) + ";" + String.valueOf(col.getGreen()) + ";" + String.valueOf(col.getBlue()) + "m\u2588");
            if (i >= 20)
            {
                sb.append("\n");
                i=0;
            } else {
                i++;
            }
        }
        return sb.toString() + "\u001B[0m";
    }
    
    private static String ansiFg(GeoColor c)
    {
        return "\u001B[38;2;" + c.getRed() + ";" + c.getGreen() + ";" + c.getBlue() + "m";
    }

    private static String ansiBg(GeoColor c)
    {
        return "\u001B[48;2;" + c.getRed() + ";" + c.getGreen() + ";" + c.getBlue() + "m";
    }

    // Convert 2 dimensional GeoColor array into ascii art
    public static String getAsciiArt(GeoColor[][] ary, boolean lineNumbers)
    {
        StringBuffer sb = new StringBuffer();
        int i = 0;
        for (int row = 0; row < ary.length ; row+=2)
        {
            if (lineNumbers)
                sb.append( "\u001B[1m\u001B[97m" + String.format("%03d", i) + ":\u001B[0m ");
            for (int col = 0; col < ary[row].length; col++)
            {
                // Each character cell holds two pixels: top (row) and bottom (row+1).
                // Transparent pixels are left to the terminal's default background.
                GeoColor top = ary[row][col];
                GeoColor bottom = (row + 1 < ary.length) ? ary[row+1][col] : null;
                boolean topClear = top.isTransparent();
                boolean bottomClear = (bottom == null) || bottom.isTransparent();

                if (topClear && bottomClear)
                {
                    sb.append(" ");
                } else if (topClear) {
                    sb.append(ansiFg(bottom) + "\u2584\u001B[0m");
                } else if (bottomClear) {
                    sb.append(ansiFg(top) + "\u2580\u001B[0m");
                } else {
                    sb.append(ansiBg(top) + ansiFg(bottom) + "\u2584\u001B[0m");
                }
            }
            sb.append("\n");
            i++;
        }
        //sb.append("\u001B[0m");
        return sb.toString();
    }
    
    public static int getHueFromColor(GeoColor c)
    {
        int red = c.getRed();
        int green = c.getGreen();
        int blue = c.getBlue();
        float[] hsb = Color.RGBtoHSB(red, green, blue, null);
        float hue = hsb[0]; 
        float saturation = hsb[1];
        float brightness = hsb[2];
        //System.err.println("[r=" + String.valueOf(red) + " g=" + String.valueOf(green) + " b=" + String.valueOf(blue) + "] hue=" + String.valueOf(hue) + " saturation=" + String.valueOf(saturation) + " brightness=" + String.valueOf(brightness));

        return Math.round(hue * 360f);
    }

    public static boolean isImage(byte[] bytes)
    {
        try
        {
            BufferedImage bi = ImageIO.read(new ByteArrayInputStream(bytes));
            return bi.getType() != BufferedImage.TYPE_CUSTOM;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isSVG(byte[] bytes)
    {
        String data = (new String(bytes)).toLowerCase().trim();
        return data.startsWith("<svg") || (data.startsWith("<?xml") && data.contains("<svg"));
    }
    
    /**
     * Decodes image bytes using ImageIO, falling back to rendering SVG
     * documents (detected by content or a .svg name) at their intrinsic size.
     * Returns null if the data can't be decoded.
     */
    public static BufferedImage decodeImage(byte[] bytes, String nameHint) throws IOException
    {
        if (bytes == null || bytes.length == 0)
            return null;
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        if (image != null)
            return image;
        SVGDocument document = loadSVG(bytes, nameHint);
        return document == null ? null : renderSVG(document, 0, 0);
    }

    /**
     * Parses SVG data detected by content or a .svg name. Returns null if the
     * data isn't SVG.
     */
    public static SVGDocument loadSVG(byte[] bytes, String nameHint)
    {
        if (bytes == null || bytes.length == 0)
            return null;
        String ext = FilenameUtils.getExtension(nameHint == null ? "" : nameHint).toLowerCase(Locale.ROOT);
        if (!isSVG(bytes) && !ext.equals("svg"))
            return null;
        // Block external file/URL references so untrusted SVGs can't read local files
        LoaderContext context = LoaderContext.builder()
            .externalResourcePolicy(ResourcePolicy.DENY_EXTERNAL)
            .build();
        return new SVGLoader().load(new ByteArrayInputStream(bytes), null, context);
    }

    /**
     * Rasterizes an SVG at width x height, stretching it like resizeImage does.
     * A width or height of 0 or less uses the SVG's intrinsic size.
     */
    public static BufferedImage renderSVG(SVGDocument document, int width, int height)
    {
        FloatSize size = document.size();
        float intrinsicWidth = Math.max(1f, size.width);
        float intrinsicHeight = Math.max(1f, size.height);
        if (width <= 0 || height <= 0)
        {
            width = (int) Math.ceil(intrinsicWidth);
            height = (int) Math.ceil(intrinsicHeight);
        }
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try
        {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.scale(width / intrinsicWidth, height / intrinsicHeight);
            document.render((java.awt.Component) null, g, new ViewBox(intrinsicWidth, intrinsicHeight));
        } finally {
            g.dispose();
        }
        return image;
    }

    /**
     * Resizes the current source image. SVG sources are re-rendered at the
     * target size (and re-paletted) instead of stretching an existing raster.
     */
    public static BufferedImage resizeSource(String amount)
    {
        if (ImageArrayTool.sourceSVG == null)
            return resizeImage(amount, ImageArrayTool.sourceImage);
        float[] target = targetSize(amount, ImageArrayTool.sourceImage.getWidth(), ImageArrayTool.sourceImage.getHeight());
        BufferedImage image = renderSVG(ImageArrayTool.sourceSVG, (int) target[0], (int) target[1]);
        if (ImageArrayTool.sourcePalette != null)
            image = applyPalette(image, ImageArrayTool.sourcePalette);
        return image;
    }

    // Load a bufferedimage from a url or path
    public static BufferedImage loadImage(String sourceImagePath)
    {
        try
        {
            return decodeImage(loadBytes(sourceImagePath), sourceImagePath);
        } catch (Exception e) {
            return null;
        }
    }

    // Load a byte array from a url or path
    public static byte[] loadBytes(String sourceTextPath)
    {
        try
        {
            String lcSourceTextPath = sourceTextPath.toLowerCase();
            if (lcSourceTextPath.startsWith("http:/") || lcSourceTextPath.startsWith("https:/"))
            {
                URL u = new URL(sourceTextPath);
                try (InputStream in = u.openStream()) {
                    BufferedInputStream bis = new BufferedInputStream(in);
                    byte[] rBytes = bis.readAllBytes();
                    bis.close();
                    in.close();
                    return rBytes;
                }
            } else {
                File sourceImageFile = new File(sourceTextPath);
                FileInputStream fis = new FileInputStream(sourceImageFile);
                byte[] rBytes = fis.readAllBytes();
                fis.close();
                return rBytes;
            }
        } catch(Exception e) {
            return new byte[]{};
        }
    }

    public static String filenameExtension(String filename)
    {
        String extension = "";
        int i = filename.lastIndexOf('.');
        if (i > 0)
        {
            extension = filename.substring(i+1);
        }
        return extension;
    }
    
    public static String base64image(BufferedImage image, String format) throws Exception
    {
        String formatLC = format.toLowerCase();
        String mime = null;
        if (formatLC.equals("png"))
            mime = "image/png";
        else if (formatLC.equals("gif"))
            mime = "image/gif";
        else if (formatLC.equals("jpeg"))
            mime = "image/jpeg";
        else if (formatLC.equals("webp"))
            mime = "image/webp";
        if (mime != null)
        {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(image, formatLC, baos);
            return base64Data(baos.toByteArray(), mime);
        } else {
            return null;
        }
    }
    

    public static String base64Data(byte[] bytes, String mime) throws Exception
    {
        if (mime != null)
        {
            String res = "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes);
            return res.trim();
        } else {
            return null;
        }
    }


    public static String get2DRGBArray(String n, String fun, GeoColor[][] ary)
    {
        int rows = ary.length;
        int cols = ary[0].length;
        StringBuffer sb = new StringBuffer(fun + " " + n + "[" + String.valueOf(rows) + "][" + String.valueOf(cols) + "] = { ");
        for (int row = 0; row < ary.length; row++)
        {
            sb.append("{");
            for (int col = 0; col < ary[row].length; col++)
            {
                Color pix = ary[row][col];
                sb.append(fun+"(" + String.valueOf(pix.getRed()) + ", " + String.valueOf(pix.getGreen()) + ", " + String.valueOf(pix.getBlue()) + ")");
                if (col+1 < ary[row].length) sb.append(", ");
            }
            sb.append("}");
            if (row+1 < ary.length) sb.append(", ");
        }
        sb.append(" };\n");
        return sb.toString();
    }

    public static String getRGBArray(String n, String fun, GeoColor[][] ary)
    {
        int total_size = ary.length * ary[0].length;
        StringBuffer sb = new StringBuffer(fun + " " + n + "[" + String.valueOf(total_size) + "] = { ");
        for (int row = 0; row < ary.length; row++)
        {
            for (int col = 0; col < ary[row].length; col++)
            {
                GeoColor pix = ary[row][col];
                sb.append(fun+"(" + String.valueOf(pix.getRed()) + ", " + String.valueOf(pix.getGreen()) + ", " + String.valueOf(pix.getBlue()) + ")");
                if (col+1 < ary[row].length || row+1 < ary.length) sb.append(", ");
            }
        }
        sb.append(" };\n");
        return sb.toString();
    }

    public static void debugMessage(String text)
    {
        System.err.println(text);
    }

    /**
     * Converts an image that ImageIO decoded into a {@code TYPE_CUSTOM} raster
     * (for example 16-bit-per-channel PNGs or unusual color spaces) into a
     * standard 8-bit image so the rest of the pipeline can process it. Images
     * that are already a standard type are returned unchanged.
     */
    public static BufferedImage normalizeImage(BufferedImage image)
    {
        if (image == null || image.getType() != BufferedImage.TYPE_CUSTOM)
            return image;
        int targetType = image.getColorModel().hasAlpha()
            ? BufferedImage.TYPE_INT_ARGB
            : BufferedImage.TYPE_INT_RGB;
        BufferedImage converted = new BufferedImage(image.getWidth(), image.getHeight(), targetType);
        Graphics2D g = converted.createGraphics();
        try
        {
            g.drawImage(image, 0, 0, null);
        } finally {
            g.dispose();
        }
        return converted;
    }

    public static InputStream readablePNG(BufferedImage img) throws IOException
    {
        ByteArrayOutputStream bArrayOutputStream = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bArrayOutputStream);
        return new ByteArrayInputStream(bArrayOutputStream.toByteArray());
    }

    /**
     * Generates a Java source file that declares a class extending BufferedImage
     * and embeds the given image as a base64-encoded PNG. The class name is
     * derived from the output file name. If the output path contains a
     * recognizable source root (src/main/java or src), the package declaration
     * is inferred from the trailing directories.
     */
    public static String generateJavaSource(File file, BufferedImage image) throws IOException
    {
        return generateJavaSource(file, image, true);
    }

    private static String generateJavaSource(File file, BufferedImage image, boolean includePackage) throws IOException
    {
        String fileName = file.getName();
        String baseName = fileName.endsWith(".java") ? fileName.substring(0, fileName.length() - 5) : fileName;
        String className = toJavaIdentifier(baseName);
        String pkg = includePackage ? inferPackage(file) : "";

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, "png", baos);
        String b64 = Base64.getEncoder().encodeToString(baos.toByteArray());

        // Split into chunks to stay below the JVM 65535-byte string literal limit.
        final int chunkSize = 60000;
        ArrayList<String> chunks = new ArrayList<String>();
        for (int i = 0; i < b64.length(); i += chunkSize)
        {
            chunks.add(b64.substring(i, Math.min(b64.length(), i + chunkSize)));
        }

        int w = image.getWidth();
        int h = image.getHeight();
        String nl = System.lineSeparator();

        StringBuilder sb = new StringBuilder();
        if (pkg != null && pkg.length() > 0)
        {
            sb.append("package ").append(pkg).append(";").append(nl).append(nl);
        }
        sb.append("import java.awt.image.BufferedImage;").append(nl);
        sb.append("import java.io.ByteArrayInputStream;").append(nl);
        sb.append("import java.io.IOException;").append(nl);
        sb.append("import java.util.Base64;").append(nl);
        sb.append("import javax.imageio.ImageIO;").append(nl).append(nl);
        sb.append("/**").append(nl);
        sb.append(" * Auto-generated by image-to-array from ").append(ImageArrayTool.sourceImageFileName).append(".").append(nl);
        sb.append(" * ").append(w).append("x").append(h).append(" embedded as base64 PNG.").append(nl);
        sb.append(" */").append(nl);
        sb.append("public class ").append(className).append(" extends BufferedImage").append(nl);
        sb.append("{").append(nl);
        sb.append("    private static final String[] DATA_PARTS = new String[] {").append(nl);
        for (int i = 0; i < chunks.size(); i++)
        {
            sb.append("        \"").append(chunks.get(i)).append("\"");
            if (i + 1 < chunks.size()) sb.append(",");
            sb.append(nl);
        }
        sb.append("    };").append(nl).append(nl);
        sb.append("    public ").append(className).append("()").append(nl);
        sb.append("    {").append(nl);
        sb.append("        super(").append(w).append(", ").append(h).append(", BufferedImage.TYPE_INT_ARGB);").append(nl);
        sb.append("        try").append(nl);
        sb.append("        {").append(nl);
        sb.append("            StringBuilder joined = new StringBuilder();").append(nl);
        sb.append("            for (String part : DATA_PARTS) joined.append(part);").append(nl);
        sb.append("            byte[] bytes = Base64.getDecoder().decode(joined.toString());").append(nl);
        sb.append("            BufferedImage src = ImageIO.read(new ByteArrayInputStream(bytes));").append(nl);
        sb.append("            for (int y = 0; y < ").append(h).append("; y++)").append(nl);
        sb.append("            {").append(nl);
        sb.append("                for (int x = 0; x < ").append(w).append("; x++)").append(nl);
        sb.append("                {").append(nl);
        sb.append("                    setRGB(x, y, src.getRGB(x, y));").append(nl);
        sb.append("                }").append(nl);
        sb.append("            }").append(nl);
        sb.append("        } catch (IOException e) {").append(nl);
        sb.append("            throw new RuntimeException(\"Failed to decode embedded image\", e);").append(nl);
        sb.append("        }").append(nl);
        sb.append("    }").append(nl);
        sb.append("}").append(nl);
        return sb.toString();
    }

    private static String toJavaIdentifier(String raw)
    {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length(); i++)
        {
            char c = raw.charAt(i);
            if (i == 0 ? Character.isJavaIdentifierStart(c) : Character.isJavaIdentifierPart(c))
            {
                sb.append(c);
            } else {
                sb.append('_');
            }
        }
        if (sb.length() == 0 || !Character.isJavaIdentifierStart(sb.charAt(0)))
        {
            sb.insert(0, '_');
        }
        return sb.toString();
    }

    private static String inferPackage(File file)
    {
        try
        {
            File parent = file.getAbsoluteFile().getParentFile();
            if (parent == null) return "";
            String path = parent.getPath().replace(File.separatorChar, '/');
            String[] roots = new String[] { "/src/main/java/", "/src/" };
            for (String root : roots)
            {
                int idx = path.indexOf(root);
                if (idx >= 0)
                {
                    String rel = path.substring(idx + root.length());
                    if (rel.length() == 0) return "";
                    return rel.replace('/', '.');
                }
            }
        } catch (Exception e) {
            // fall through
        }
        return "";
    }

    public static void outputImage(File file, String type) throws Exception
    {
        try (OutputStream out = Files.newOutputStream(file.toPath()))
        {
            writeImage(out, file, type);
        }
        debugMessage("Wrote (" + type + "): " + file.toString());
    }

    private static void writeImage(OutputStream out, File name, String type) throws Exception
    {
        if (type.equals("ico"))
        {
            ArrayList<BufferedImage> icons = new ArrayList<BufferedImage>();
            for (String size : new String[] { "16x16", "32x32", "48x48", "64x64", "128x128" })
                icons.add(resizeSource(size));
            int[] bpps = new int[icons.size()];
            Arrays.fill(bpps, 32);
            ICOEncoder.write(icons, bpps, out);
        } else if (type.equals("icns")) {
            try (IcnsBuilder builder = IcnsBuilder.getInstance())
            {
                builder.add(IcnsType.ICNS_16x16_JPEG_PNG_IMAGE, readablePNG(resizeSource("16x16")));
                builder.add(IcnsType.ICNS_32x32_JPEG_PNG_IMAGE, readablePNG(resizeSource("32x32")));
                builder.add(IcnsType.ICNS_64x64_JPEG_PNG_IMAGE, readablePNG(resizeSource("64x64")));
                builder.add(IcnsType.ICNS_128x128_JPEG_PNG_IMAGE, readablePNG(resizeSource("128x128")));
                builder.add(IcnsType.ICNS_256x256_JPEG_PNG_IMAGE, readablePNG(resizeSource("256x256")));
                builder.add(IcnsType.ICNS_512x512_JPEG_PNG_IMAGE, readablePNG(resizeSource("512x512")));
                try (IcnsIcons icons = builder.build())
                {
                    icons.writeTo(out);
                }
            }
        } else if (type.equals("html") || type.equals("md")) {
            String data = base64image(ImageArrayTool.sourceImage, "PNG");
            String text = type.equals("html")
                ? "<img id=\"ita_" + ImageArrayTool.sourceImageBaseName + "\" src=\"" + data + "\" />"
                : "![ita_" + ImageArrayTool.sourceImageBaseName + "](" + data + ")";
            out.write((text + System.lineSeparator()).getBytes(StandardCharsets.UTF_8));
        } else if (type.equals("java")) {
            boolean includePackage = name != null;
            File javaName = includePackage ? name : new File(ImageArrayTool.sourceImageBaseName + ".java");
            out.write(generateJavaSource(javaName, ImageArrayTool.sourceImage, includePackage).getBytes(StandardCharsets.UTF_8));
        } else {
            BufferedImage image = ImageArrayTool.sourceImage;
            if ((type.equals("jpg") || type.equals("jpeg") || type.equals("bmp"))
                    && image.getColorModel().hasAlpha())
            {
                BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = rgb.createGraphics();
                try {
                    graphics.drawImage(image, 0, 0, null);
                } finally {
                    graphics.dispose();
                }
                image = rgb;
            }
            if (!ImageIO.write(image, type, out))
                throw new IOException("No image writer available for format: " + type);
        }
    }

    public static String javaEscapedString(String input)
    {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : input.toCharArray())
        {
            switch (c)
            {
                case '\\': sb.append("\\\\"); break;
                case '"':  sb.append("\\\""); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    // Escape control chars (e.g. ESC in ANSI codes) and non-ASCII (block glyphs)
                    if (c < 0x20 || c > 0x7E)
                        sb.append(String.format("\\u%04X", (int) c));
                    else
                        sb.append(c);
            }
        }
        return sb.append("\"").toString();
    }

    public static void main(String[] args) throws IOException 
    {
        WindowsConsole.useUtf8();
        System.setProperty("java.awt.headless", "true");
        ImageArrayTool.ansiColors = new LinkedHashMap();
        
        // Regular Colors
        ImageArrayTool.ansiColors.put(new GeoColor(0, 0, 0), "\u001B[30m");
        ImageArrayTool.ansiColors.put(new GeoColor(0, 0, 170), "\u001B[34m");
        ImageArrayTool.ansiColors.put(new GeoColor(0, 170 ,0), "\u001B[32m");
        ImageArrayTool.ansiColors.put(new GeoColor(0, 170, 170), "\u001B[36m");
        ImageArrayTool.ansiColors.put(new GeoColor(170, 0, 0), "\u001B[31m");
        ImageArrayTool.ansiColors.put(new GeoColor(170, 0, 170), "\u001B[35m");
        ImageArrayTool.ansiColors.put(new GeoColor(170, 170, 0), "\u001B[33m");
        ImageArrayTool.ansiColors.put(new GeoColor(170,170,170), "\u001B[37m");
        
        // Bright Colors
        ImageArrayTool.ansiColors.put(new GeoColor(85,85,85), "\u001B[90m");
        ImageArrayTool.ansiColors.put(new GeoColor(255,85,85), "\u001B[91m");
        ImageArrayTool.ansiColors.put(new GeoColor(85,255,85), "\u001B[92m");
        ImageArrayTool.ansiColors.put(new GeoColor(255,255,85), "\u001B[93m");
        ImageArrayTool.ansiColors.put(new GeoColor(85,85,255), "\u001B[94m");
        ImageArrayTool.ansiColors.put(new GeoColor(255,85,255), "\u001B[95m");
        ImageArrayTool.ansiColors.put(new GeoColor(85,255,255), "\u001B[96m");
        ImageArrayTool.ansiColors.put(new GeoColor(255,255,255), "\u001B[97m");
        
        CommandLine cmd = null;
        Options options = new Options();
        try
        {
            CommandLineParser parser = new DefaultParser();
            boolean rowNumbers = false;
            StringBuffer output = new StringBuffer();

            options.addOption(new Option("d", "details", false, "Add image details to output"));
            options.addOption(new Option("?", "help", false, "Shows help"));

            Option inputOption = Option.builder("i").desc("Input files or URLs (png,jpg,md,html,bmp,gif,txt,webp,svg)").hasArgs().longOpt("input").valueSeparator(' ').build();
            options.addOption(inputOption);
            
            options.addOption(new Option("p", "input-palette", true, "Input image file for color palette filter"));
            options.addOption(new Option("s", "scale", true, "Scale image (ex: 320x240 or 0.5)"));

            Option outputOption = Option.builder("o").desc("Output a file instead of STDOUT (txt,html,md,java,png,bmp,gif,jpg,webp,ico,icns)").hasArgs().longOpt("output").valueSeparator(' ').build();
            options.addOption(outputOption);
            options.addOption(new Option("f", "output-format", true, "Override the output format (txt,html,md,java,png,bmp,gif,jpg,webp,ico,icns)"));
            options.addOption(new Option("c", "output-rgb-array", true, "Add a RGB C/C++ struct array to the output"));
            options.addOption(new Option("x", "output-rgb-2d-array", true, "Add a RGB two dimensional C/C++ struct array to the output"));
            options.addOption(new Option("e", "output-base64", true, "Add a base64 string to the output (argument is format JPEG,GIF,PNG,WEBP)"));
            Option asciiOption = new Option("a", "output-ascii", true, "Add a 24-bit ASCII art image to the output. Optional args are \"no_scale\" which will not reduce the image to standard terminal size, and \"row_numbers\" which will add row numbers to each line.");
            asciiOption.setOptionalArg(true);
            options.addOption(asciiOption);
            //options.addOption(new Option("r", "row-numbers", false, "Include row numbers on ASCII art"));
            Option inlineOption = new Option("b", "inline-resources", true, "Replace all external resources (images, css, javascript, fonts, icons, media) in an html or markdown document with base64 data URIs. The document type is auto-detected, optionally pass \"html\" or \"markdown\" to force it.");
            inlineOption.setOptionalArg(true);
            options.addOption(inlineOption);

            cmd = parser.parse(options, args);

            ResourceInliner inliner = null;
            if (cmd.hasOption("b"))
            {
                inliner = new ResourceInliner(ResourceInliner.parseDocumentType(cmd.getOptionValue("b")));
            }

            if (cmd.hasOption("?") || cmd.getOptions().length == 0)
            {
                showHelp(options);
            }

            String[] sourceImageParameters = cmd.getOptionValues('i');
            if (sourceImageParameters == null || sourceImageParameters.length == 0)
                throw new IllegalArgumentException("An input is required; use -i to specify one");
            String outputFormat = cmd.getOptionValue("f");
            if (outputFormat != null)
            {
                outputFormat = outputFormat.toLowerCase(Locale.ROOT);
                if (!Arrays.asList("txt", "html", "md", "java", "png", "bmp", "gif", "jpg", "webp", "ico", "icns").contains(outputFormat))
                    throw new IllegalArgumentException("Unsupported output format: " + outputFormat);
                boolean textOptions = cmd.hasOption("a") || cmd.hasOption("b") || cmd.hasOption("c")
                    || cmd.hasOption("d") || cmd.hasOption("e") || cmd.hasOption("x");
                if (!outputFormat.equals("txt") && textOptions)
                    throw new IllegalArgumentException("Text output options cannot be combined with -f " + outputFormat);
                if (outputFormat.equals("txt") && !textOptions)
                    throw new IllegalArgumentException("-f txt requires a text output option such as -c, -a, or -d");
                if (!outputFormat.equals("txt") && !cmd.hasOption("o")
                        && sourceImageParameters.length != 1)
                    throw new IllegalArgumentException("Formatted output to stdout requires exactly one input");
            }
            debugMessage("Input Files: " + Arrays.asList(sourceImageParameters).toString());
            boolean inputFailure = false;
            for(int i = 0; i < sourceImageParameters.length; i++)
            {
                String sourceImageParameter = sourceImageParameters[i];
                ImageArrayTool.sourceImageFileName = FilenameUtils.getName(sourceImageParameter);
                ImageArrayTool.sourceImagePath = FilenameUtils.getPath(sourceImageParameter);
                ImageArrayTool.sourceImageBaseName = FilenameUtils.getBaseName(sourceImageParameter);
                ResourceInliner.Resource document = null;
                if (inliner != null)
                {
                    document = ResourceInliner.fetch(sourceImageParameter);
                    ImageArrayTool.sourceData = (document != null) ? document.data : new byte[]{};
                } else {
                    ImageArrayTool.sourceData = loadBytes(sourceImageParameter);
                }
                ImageArrayTool.sourceSVG = null;
                ImageArrayTool.sourcePalette = null;
                try
                {
                    ImageArrayTool.sourceImage = ImageIO.read(new ByteArrayInputStream(ImageArrayTool.sourceData));
                    if (ImageArrayTool.sourceImage == null)
                    {
                        ImageArrayTool.sourceSVG = loadSVG(ImageArrayTool.sourceData, sourceImageParameter);
                        if (ImageArrayTool.sourceSVG != null)
                            ImageArrayTool.sourceImage = renderSVG(ImageArrayTool.sourceSVG, 0, 0);
                    }
                    if (ImageArrayTool.sourceImage != null)
                    {
                        // ImageIO decodes some inputs (e.g. 16-bit-per-channel PNGs)
                        // into a TYPE_CUSTOM raster. Down-convert to a standard 8-bit
                        // image instead of discarding it, which previously caused ita
                        // to silently produce no output.
                        ImageArrayTool.sourceImage = normalizeImage(ImageArrayTool.sourceImage);
                    }
                } catch (Exception e) {
                    ImageArrayTool.sourceImage = null;
                    debugMessage("Failed to read image: " + sourceImageParameter + " (" + e.getMessage() + ")");
                }

                if (ImageArrayTool.sourceImage == null && inliner == null)
                {
                    debugMessage("Error: Could not load '" + sourceImageParameter + "' as an image.");
                    inputFailure = true;
                }
                
                if (inliner != null)
                {
                    if (document == null)
                    {
                        debugMessage("Error: Could not load '" + sourceImageParameter + "'.");
                        inputFailure = true;
                    } else {
                        output.append(inliner.inlineDocument(document));
                    }
                }

                if (ImageArrayTool.sourceImage != null)
                {
                    if (cmd.hasOption("p") && ImageArrayTool.sourceImage != null)
                    {
                        String palettePath = cmd.getOptionValue('p',"palette.png");
                        BufferedImage paletteImage = decodeImage(Files.readAllBytes(new File(palettePath).toPath()), palettePath);
                        Set<GeoColor> newPalette = reducePalette(getPalette(paletteImage), 256);
                        ImageArrayTool.sourcePalette = newPalette;
                        ImageArrayTool.sourceImage = applyPalette(ImageArrayTool.sourceImage, newPalette);
                    }
                    
                    if (cmd.hasOption("s") && ImageArrayTool.sourceImage != null)
                    {
                        ImageArrayTool.sourceImage = resizeSource(cmd.getOptionValue('s',"48x48"));
                    }

                    // All Filters should be bfore this line
                    GeoColor[][] sourceImageArray = convertTo2DArray(ImageArrayTool.sourceImage);
                    
                    
                    if (cmd.hasOption("a"))
                    {
                        String asciiOptions = cmd.getOptionValue('a',"");
                        rowNumbers = asciiOptions.contains("row_numbers");
                        if (asciiOptions.contains("no_scale") || cmd.hasOption("s"))
                        {
                            if (asciiOptions.contains("java_string"))
                                output.append(javaEscapedString(getAsciiArt(sourceImageArray, rowNumbers)));
                            else
                                output.append(getAsciiArt(sourceImageArray, rowNumbers));
                        } else {
                            int term_h = 48;
                            int term_w = 72;
                            debugMessage("Auto-Scaling for ASCII ART");
                            float w = (float) ImageArrayTool.sourceImage.getWidth();
                            float h = (float) ImageArrayTool.sourceImage.getHeight();
                            BufferedImage scaledSourceImage = ImageArrayTool.sourceImage;
                            if (h > w)
                            {   // We're going to get cut off on height
                                if (h > term_h)
                                {
                                    float new_height = term_h;
                                    float new_width = w * (new_height / h);
                                    String new_dim = String.valueOf((int) new_width) + "x" + String.valueOf((int) new_height);
                                    debugMessage(" * Terminal Height Exceeded - New size = " + new_dim);
                                    scaledSourceImage = resizeSource(new_dim);
                                }
                            } else {
                                // We're going to get cut off on width
                                if (w > term_w)
                                {
                                    float new_width = term_w;
                                    float new_height = h * (new_width / w);
                                    String new_dim = String.valueOf((int) new_width) + "x" + String.valueOf((int) new_height);
                                    debugMessage(" * Terminal Width Exceeded - New size = " + new_dim);
                                    scaledSourceImage = resizeSource(new_dim);
                                }
                            }
                            GeoColor[][] sourceImageArrayScaled = convertTo2DArray(scaledSourceImage);
                            if (asciiOptions.contains("java_string"))
                            {
                                output.append(javaEscapedString(getAsciiArt(sourceImageArrayScaled, rowNumbers)));
                            } else {
                                output.append(getAsciiArt(sourceImageArrayScaled, rowNumbers));
                            }
                        }
                    }
                    
                    if (cmd.hasOption("d"))
                    {
                        Set<GeoColor> palette = getPalette(ImageArrayTool.sourceImage);
                        Set<GeoColor> reducedPalette = reducePalette(palette, 256);
                        String cStrip = getColorStrip(reducedPalette);
                        int w = ImageArrayTool.sourceImage.getWidth();
                        int h = ImageArrayTool.sourceImage.getHeight();
                        output.append(System.lineSeparator());
                        output.append("// filename = " + ImageArrayTool.sourceImageFileName + System.lineSeparator());
                        output.append("// basename = " + ImageArrayTool.sourceImageBaseName + System.lineSeparator());
                        output.append("// path = " + ImageArrayTool.sourceImagePath + System.lineSeparator());
                        output.append("// colors = " + String.valueOf(palette.size()) + System.lineSeparator());
                        output.append("// image type = " + bufferedImageTypeName(ImageArrayTool.sourceImage.getType()) + System.lineSeparator());
                        output.append("// width = " + String.valueOf(w) + System.lineSeparator());
                        output.append("// height = " + String.valueOf(h) + System.lineSeparator());
                        output.append("// pixels = " + String.valueOf(w*h) + System.lineSeparator());
                        output.append(System.lineSeparator());
                        output.append("reduced palette [256]:" + System.lineSeparator() + cStrip + System.lineSeparator() + System.lineSeparator());
                    }
                    
                    if (cmd.hasOption("c"))
                    {
                        output.append(getRGBArray(ImageArrayTool.sourceImageBaseName, cmd.getOptionValue('c',"CRGB"), sourceImageArray) + System.lineSeparator());
                    }
                    
                    if (cmd.hasOption("x"))
                    {
                        output.append(get2DRGBArray(ImageArrayTool.sourceImageBaseName, cmd.getOptionValue('x',"CRGB"), sourceImageArray) + System.lineSeparator());
                    }

                    if (cmd.hasOption("e"))
                    {
                        output.append(base64image(ImageArrayTool.sourceImage, cmd.getOptionValue("e","PNG")));
                    }

                    if (cmd.hasOption("o") && output.length() == 0 && !"txt".equals(outputFormat))
                    {
                        String[] outputFilenames = cmd.getOptionValues('o');
                        if (outputFilenames.length == 1)
                        {
                            String filename = outputFilenames[0];
                            if (outputFilenames[0].startsWith("."))
                            {
                                filename = ImageArrayTool.sourceImageBaseName + outputFilenames[0];
                            }
                            String ext = outputFormat != null ? outputFormat : filenameExtension(filename).toLowerCase(Locale.ROOT);
                            outputImage(new File(filename), ext);
                        } else {
                            for (int n = 0; n < outputFilenames.length; n++)
                            {
                                String filename = outputFilenames[n];
                                if (filename.startsWith("."))
                                {
                                    filename = ImageArrayTool.sourceImageBaseName + filename;
                                    String ext = outputFormat != null ? outputFormat : filenameExtension(filename).toLowerCase(Locale.ROOT);
                                    outputImage(new File(filename), ext);
                                } else if (n == i) {
                                    String ext = outputFormat != null ? outputFormat : filenameExtension(filename).toLowerCase(Locale.ROOT);
                                    outputImage(new File(filename), ext);
                                }
                            }
                        }
                    } else if (!cmd.hasOption("o") && outputFormat != null && !outputFormat.equals("txt")) {
                        writeImage(System.out, null, outputFormat);
                        System.out.flush();
                        if (System.out.checkError())
                            throw new IOException("Failed to write to stdout");
                    }
                }
            }

            if (output.length() > 0)
            {
                if (cmd.hasOption("o"))
                {
                    String filename = cmd.getOptionValue('o',"output.txt");
                    if (filename.startsWith("."))
                    {
                        filename = ImageArrayTool.sourceImageBaseName + filename;
                    }
                    BufferedWriter bwr = new BufferedWriter(new FileWriter(new File(filename)));
                    bwr.write(output.toString());
                    bwr.flush();
                    bwr.close();
                    debugMessage("Wrote: " + filename);
                } else {
                    System.out.println(output.toString());
                }
            }

            if (inputFailure)
            {
                System.exit(1);
            }
        } catch (ParseException pe) {
            System.err.println("ita: error: " + pe.getMessage());
            System.exit(1);
        } catch (Exception e) {
            System.err.println("ita: error: " + e.getMessage());
            e.printStackTrace(System.err);
            System.exit(1);
        }
        
        
    }
    
    public static void showHelp(Options options)
    {
        HelpFormatter formatter = new HelpFormatter();
        formatter.printHelp( "ita", "Image To Array: A tool for converting images to different forms of code" + System.lineSeparator() + "Project Page - https://openstatic.org/projects/imagetoarray/", options, "");
        System.exit(0);
    }
}
