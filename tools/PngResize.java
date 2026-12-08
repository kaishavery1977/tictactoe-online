import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;

/** Tiny screenshot downscaler for device verification. */
public final class PngResize {
    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            System.err.println("usage: PngResize in.png out.png maxWidth");
            System.exit(2);
        }
        BufferedImage src = ImageIO.read(new File(args[0]));
        int maxW = Integer.parseInt(args[2]);
        int w = Math.min(maxW, src.getWidth());
        int h = Math.round(src.getHeight() * (w / (float) src.getWidth()));
        BufferedImage dst = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        ImageIO.write(dst, "png", new File(args[1]));
        System.out.println("wrote " + args[1] + " " + w + "x" + h);
    }
}
