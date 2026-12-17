package p.documents;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class TextFileExtractor {
    static String extract(Path path) throws DocumentException {
        try {
            long size = Files.size(path);
            if (size == 0) throw new DocumentException(DocumentException.Reason.EMPTY, "The selected file is empty.");
            if (size > DocumentLimits.MAX_TEXT_CHARS * 4L) {
                throw new DocumentException(DocumentException.Reason.TOO_LARGE, "Extracted text exceeds the 1,000,000 character limit.");
            }
            byte[] bytes = Files.readAllBytes(path);
            String text;
            try {
                text = StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes)).toString();
            } catch (CharacterCodingException e) {
                throw new DocumentException(DocumentException.Reason.INVALID, "Text files must be valid UTF-8.", e);
            }
            if (text.trim().isEmpty()) throw new DocumentException(DocumentException.Reason.EMPTY, "The file contains no text.");
            if (text.length() > DocumentLimits.MAX_TEXT_CHARS) {
                throw new DocumentException(DocumentException.Reason.TOO_LARGE, "Extracted text exceeds the 1,000,000 character limit.");
            }
            if (text.indexOf('\0') >= 0) throw new DocumentException(DocumentException.Reason.INVALID, "The file does not appear to be plain UTF-8 text.");
            return text.replace("\r\n", "\n").replace('\r', '\n');
        } catch (IOException e) {
            throw new DocumentException(DocumentException.Reason.IO, "Could not read the text file.", e);
        }
    }
}
