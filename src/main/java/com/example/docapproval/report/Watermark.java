package com.example.docapproval.report;

import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperReportsContext;
import net.sf.jasperreports.renderers.AbstractRenderer;
import net.sf.jasperreports.renderers.Graphics2DRenderable;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;

/**
 * Diagonal text drawn behind the page content. JasperReports only rotates text elements by
 * 90 degrees, so this paints the glyph outlines itself; they stay vectors in the PDF.
 */
public class Watermark extends AbstractRenderer implements Graphics2DRenderable {
    private static final long serialVersionUID = 1L;
    private final String text;

    public Watermark(String text) {
        this.text = text;
    }

    public String getText() { return text; }

    @Override
    public void render(JasperReportsContext context, Graphics2D graphics, Rectangle2D area) throws JRException {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            double diagonal = Math.hypot(area.getWidth(), area.getHeight());
            Font font = new Font(Font.SANS_SERIF, Font.BOLD, 100);
            GlyphVector probe = font.createGlyphVector(g.getFontRenderContext(), text);
            float size = (float) Math.min(140, 100 * diagonal * 0.72 / probe.getLogicalBounds().getWidth());
            GlyphVector glyphs = font.deriveFont(size).createGlyphVector(g.getFontRenderContext(), text);
            Rectangle2D bounds = glyphs.getVisualBounds();

            g.translate(area.getCenterX(), area.getCenterY());
            g.rotate(-Math.atan2(area.getHeight(), area.getWidth()));
            g.setColor(new Color(225, 225, 225));
            g.fill(glyphs.getOutline((float) -bounds.getCenterX(), (float) -bounds.getCenterY()));
        } finally {
            g.dispose();
        }
    }
}
