package starshack.script;

import starshack.utility.Utils;

import javax.tools.DiagnosticListener;
import javax.tools.JavaFileObject;
import java.util.Locale;

public class ScriptDiagnosticListener implements DiagnosticListener<JavaFileObject> {

    @Override
    public void report(final javax.tools.Diagnostic<? extends JavaFileObject> diagnostic) {
        final String message = diagnostic.getMessage(null);
        if (message.contains("SpongePowered")) {
            return;
        }
        if (diagnostic.getSource() != null) {
            Utils.sendDebugMessage("§cError loading script §b" + Utils.extractFileName(((JavaSourceFromString) diagnostic.getSource()).name));
        }
        final JavaFileObject javaFileObject = diagnostic.getSource();
        if (javaFileObject != null) {
            int indentIndex = message.indexOf("\n");
            String error = diagnostic.getMessage(Locale.getDefault());
            Utils.sendDebugMessage(" §7err: §c" + (indentIndex == -1 ? error : error.substring(0, indentIndex)));
            Utils.sendDebugMessage(" §7line: §c" + (diagnostic.getLineNumber() - ((JavaSourceFromString) diagnostic.getSource()).extraLines));
            String sourceContent = ((JavaSourceFromString) diagnostic.getSource()).getCharContent(true).toString();
            long rawStart = diagnostic.getStartPosition();
            long rawEnd = diagnostic.getEndPosition();
            // Diagnostic.NOPOS (-1) is common for classpath/symbol diagnostics;
            // guard it so an invalid substring does not hide the real compile error.
            if (rawStart < 0 || rawEnd < rawStart || rawStart >= sourceContent.length()) {
                return;
            }
            int startPos = (int) rawStart;
            int endPos = (int) Math.min(rawEnd, sourceContent.length());
            int srcIndentIndex = sourceContent.indexOf("\n", startPos);
            if (srcIndentIndex != -1 && srcIndentIndex < endPos) {
                Utils.sendDebugMessage(" §7src: §c" + sourceContent.substring(startPos, srcIndentIndex));
            } else {
                Utils.sendDebugMessage(" §7src: §c" + sourceContent.substring(startPos, endPos));
            }
        }
    }
}
