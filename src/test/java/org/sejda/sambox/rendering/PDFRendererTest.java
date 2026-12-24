package org.sejda.sambox.rendering;

import static org.junit.Assert.assertNull;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;

import org.junit.Test;
import org.sejda.io.SeekableSources;
import org.sejda.sambox.cos.COSArray;
import org.sejda.sambox.cos.COSDictionary;
import org.sejda.sambox.cos.COSInteger;
import org.sejda.sambox.cos.COSName;
import org.sejda.sambox.input.PDFParser;
import org.sejda.sambox.pdmodel.PDDocument;
import org.sejda.sambox.pdmodel.PDPage;
import org.sejda.sambox.pdmodel.PDPageContentStream;
import org.sejda.sambox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.sejda.sambox.pdmodel.interactive.annotation.PDAnnotationMarkup;
import javax.imageio.ImageIO;

public class PDFRendererTest {

    private static final File TARGETPDFDIR = new File("target/pdfs");

    @Test
    public void test_LCMSError13_CouldntLinkTheProfilesError() throws IOException {
        try (PDDocument doc = PDFParser.parse(SeekableSources.seekableSourceFrom(new File(TARGETPDFDIR, "PDFBOX_LCMS_Error_13.pdf")))) {
            for(int i = 0; i < doc.getNumberOfPages(); i++) {
                new PDFRenderer(doc).renderImage(i);
            }
        }
    }

    @Test
    public void disabledTextContentRendering() throws IOException {
        String inputResPath = "/sambox/text-image-rendering.pdf";
        try (PDDocument doc = PDFParser.parse(SeekableSources.onTempFileSeekableSourceFrom(
                getClass().getResourceAsStream(inputResPath)))) {
            PDFRenderer renderer = new PDFRenderer(doc){
                @Override
                protected PageDrawer createPageDrawer(PageDrawerParameters parameters) throws IOException {
                    PageDrawer drawer = super.createPageDrawer(parameters);
                    drawer.setTextContentRendered(false);
                    return drawer;
                }
            };
            
            BufferedImage image = renderer.renderImage(0);
            File actual = Files.createTempFile("text-image-rendering", "jpg").toFile();
            actual.deleteOnExit();
            ImageIO.write(image, "jpeg", new FileOutputStream(actual));
            
            File expected = new File(this.getClass().getResource(inputResPath.replace(".pdf", ".jpg")).getFile());
            ImageCompareUtils.assertSameContents(expected, actual);
        }
    }

    @Test
    public void disabledImageContentRendering() throws IOException
    {
        String inputResPath = "/sambox/text-image-rendering.pdf";
        try (PDDocument doc = PDFParser.parse(SeekableSources.onTempFileSeekableSourceFrom(
                getClass().getResourceAsStream(inputResPath))))
        {
            PDFRenderer renderer = new PDFRenderer(doc)
            {
                @Override
                protected PageDrawer createPageDrawer(PageDrawerParameters parameters)
                        throws IOException
                {
                    PageDrawer drawer = super.createPageDrawer(parameters);
                    drawer.setImageContentRendered(false);
                    return drawer;
                }
            };

            BufferedImage image = renderer.renderImage(0);
            File actual = Files.createTempFile("text-image-rendering_no_images", ".jpg").toFile();
            actual.deleteOnExit();
            ImageIO.write(image, "jpeg", new FileOutputStream(actual));

            File expected = new File(
                    this.getClass().getResource("/sambox/text-image-rendering_no_images.jpg")
                            .getFile());
            ImageCompareUtils.assertSameContents(expected, actual);
        }
    }

    @Test
    public void freeTextWithoutRectDoesNotThrow()
    {
        PDAnnotationMarkup annotation = new PDAnnotationMarkup();
        annotation.getCOSObject().setName(COSName.SUBTYPE, PDAnnotationMarkup.SUB_TYPE_FREETEXT);
        annotation.setContents("hello");
        annotation.constructAppearances();
        assertNull(annotation.getNormalAppearanceStream());
    }

    @Test
    public void malformedExtGStateDashPatternIsIgnored() throws IOException {
        COSArray[] malformed = { new COSArray(), new COSArray(new COSArray()),
                new COSArray(new COSArray(), COSName.A),
                new COSArray(new COSArray(), COSInteger.ZERO, COSInteger.ZERO) };
        for (COSArray dash : malformed) {
            try (PDDocument doc = new PDDocument()) {
                PDPage page = new PDPage();
                doc.addPage(page);
                COSDictionary dict = new COSDictionary();
                dict.setItem(COSName.D, dash);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.setGraphicsStateParameters(new PDExtendedGraphicsState(dict));
                    cs.moveTo(10, 10);
                    cs.lineTo(100, 100);
                    cs.stroke();
                }
                new PDFRenderer(doc).renderImage(0);
            }
        }
    }
}
