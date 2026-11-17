package io.github.halcyonsong.knowledge.common.util;

import org.commonmark.node.Code;
import org.commonmark.node.Heading;
import org.commonmark.node.Node;
import org.commonmark.node.Text;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.markdown.MarkdownRenderer;

import java.util.ArrayList;
import java.util.List;

public final class MarkdownChunkUtil {

    private MarkdownChunkUtil() {
    }

    /**
     * Markdown章节：一个标题及其下属内容，headingLevel为0表示首个标题之前的内容
     */
    public record MarkdownSection(String text, int headingLevel, String headingTitle) {
    }

    /**
     * 按标题结构切分markdown文本，代码块、表格等块级元素不会被切断
     */
    public static List<MarkdownSection> splitByHeadings(String markdown) {
        List<MarkdownSection> sections = new ArrayList<>();

        if (markdown == null || markdown.isBlank()) {
            return sections;
        }

        Parser parser = Parser.builder().build();
        MarkdownRenderer renderer = MarkdownRenderer.builder().build();

        StringBuilder currentText = new StringBuilder();
        int currentLevel = 0;
        String currentTitle = "";

        for (Node node = parser.parse(markdown).getFirstChild(); node != null; node = node.getNext()) {
            if (node instanceof Heading heading) {
                flushSection(sections, currentText, currentLevel, currentTitle);

                currentLevel = heading.getLevel();
                currentTitle = extractText(heading);
                currentText.append(currentTitle).append('\n');
            } else {
                if (currentText.isEmpty()) {
                    currentLevel = 0;
                    currentTitle = "";
                }
                currentText.append(renderer.render(node));
            }
        }

        flushSection(sections, currentText, currentLevel, currentTitle);

        return sections;
    }

    private static void flushSection(List<MarkdownSection> sections,
                                     StringBuilder currentText,
                                     int currentLevel,
                                     String currentTitle) {
        String text = currentText.toString().trim();
        currentText.setLength(0);
        if (!text.isBlank()) {
            sections.add(new MarkdownSection(text, currentLevel, currentTitle));
        }
    }

    private static String extractText(Node node) {
        StringBuilder textBuilder = new StringBuilder();
        collectText(node, textBuilder);
        return textBuilder.toString().trim();
    }

    private static void collectText(Node node, StringBuilder textBuilder) {
        if (node instanceof Text text) {
            textBuilder.append(text.getLiteral());
        } else if (node instanceof Code code) {
            textBuilder.append(code.getLiteral());
        }
        for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
            collectText(child, textBuilder);
        }
    }
}
