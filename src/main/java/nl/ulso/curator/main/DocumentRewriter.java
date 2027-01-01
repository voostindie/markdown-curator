package nl.ulso.curator.main;

import nl.ulso.curator.vault.*;
import nl.ulso.dictionary.Dictionary;

import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static java.lang.System.lineSeparator;
import static java.util.stream.Collectors.toMap;

/// Writes a Markdown version of a Document, with new front matter and new query outputs. Everything
/// but the front matter and query output is written as is; there are no other changes compared to
/// the file on disk, with two minor exceptions; see below.
///
/// Things to note:
///
/// - If the new front matter is an empty dictionary, the original front matter, if any, is written
/// as is.
/// - Every query in the document MUST be provided with new output, otherwise this is a programming
/// error.
/// - A newline is ALWAYS written at the end of the file, even if the source document didn't have
/// one.
/// - All text is written in Unicode NFC, because documents are normalized when they are read. Text
/// that was in another form on disk looks the same, but consists of different bytes.
///
final class DocumentRewriter
    extends BreadthFirstVaultVisitor
{
    private final StringWriter out;
    private final Dictionary newFrontMatter;
    private final Map<QueryBlock, QueryOutput> queryOutputs;

    public DocumentRewriter(Dictionary newFrontMatter, List<QueryOutput> queryOutputs)
    {
        this.newFrontMatter = newFrontMatter;
        this.queryOutputs =
            queryOutputs.stream().collect(toMap(QueryOutput::queryBlock, Function.identity()));
        this.out = new StringWriter();
    }

    @Override
    public void visit(Section section)
    {
        out.write(section.toMarkdown());
        super.visit(section);
    }

    @Override
    public void visit(FrontMatter frontMatter)
    {
        if (newFrontMatter.isEmpty())
        {
            out.write(frontMatter.markdown());
        }
        else
        {
            out.write("---");
            out.write(lineSeparator());
            out.write(newFrontMatter.toYamlString());
            out.write("---");
            out.write(lineSeparator());
        }
    }

    @Override
    public void visit(CodeBlock codeBlock)
    {
        out.write(codeBlock.toMarkdown());
    }

    @Override
    public void visit(QueryBlock queryBlock)
    {
        var queryOutput = queryOutputs.get(queryBlock);
        if (queryOutput == null)
        {
            throw new IllegalStateException("Missing output for query block");
        }
        out.write(queryBlock.toMarkdown(queryOutput.content(), queryOutput.hash()));
    }

    @Override
    public void visit(TextBlock textBlock)
    {
        out.write(textBlock.markdown());
    }

    static String rewriteDocument(DocumentUpdate documentUpdate)
    {
        var writer =
            new DocumentRewriter(documentUpdate.frontMatter(), documentUpdate.queryOutputs());
        documentUpdate.document().accept(writer);
        return writer.out.toString();
    }
}
