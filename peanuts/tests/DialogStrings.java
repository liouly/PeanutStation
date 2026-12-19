import com.sun.source.tree.*;
import com.sun.source.util.*;
import javax.tools.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Collect Java literals at dialog boundaries, without compiling Android dependencies. */
class DialogStrings extends TreeScanner<Void, Void> {
    private final CompilationUnitTree unit;
    private final SourcePositions positions;

    DialogStrings(CompilationUnitTree unit, SourcePositions positions) {
        this.unit = unit;
        this.positions = positions;
    }

    private void check(ExpressionTree arg, boolean joined) {
        if (arg instanceof LiteralTree lit && lit.getValue() instanceof String value) {
            long line = unit.getLineMap().getLineNumber(positions.getStartPosition(unit, arg));
            System.out.println(unit.getSourceFile().getName() + ":" + line + "\t" + joined + "\t"
                    + Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8)));
        } else if (arg instanceof ConditionalExpressionTree c) {
            check(c.getTrueExpression(), joined);
            check(c.getFalseExpression(), joined);
        } else if (arg instanceof NewArrayTree items && items.getInitializers() != null) {
            items.getInitializers().forEach(item -> check(item, joined));
        } else if (arg instanceof ParenthesizedTree p) {
            check(p.getExpression(), joined);
        } else if (arg instanceof BinaryTree b && b.getKind() == Tree.Kind.PLUS) {
            check(b.getLeftOperand(), true);
            check(b.getRightOperand(), true);
        }
    }

    @Override public Void visitMethodInvocation(MethodInvocationTree call, Void unused) {
        if (call.getMethodSelect() instanceof MemberSelectTree select) {
            String name = select.getIdentifier().toString();
            var args = call.getArguments();
            if (name.matches("set(Title|Message|Items|SingleChoiceItems|MultiChoiceItems|PositiveButton|NeutralButton|NegativeButton)") && !args.isEmpty())
                check(args.get(0), false);
            if (select.getExpression().toString().matches("(.*\\.)?P?Ui")) {
                int end = switch (name) {
                    case "sheet" -> 2;
                    case "explain" -> 3;
                    case "warnChip", "confirmDanger" -> 4;
                    default -> 0;
                };
                for (int i = 1; i < Math.min(end, args.size()); i++) check(args.get(i), false);
            }
        }
        return super.visitMethodInvocation(call, unused);
    }

    public static void main(String[] args) throws Exception {
        var compiler = ToolProvider.getSystemJavaCompiler();
        var files = new ArrayList<Path>();
        for (String root : args) try (var paths = Files.walk(Path.of(root))) {
            paths.filter(p -> p.toString().endsWith(".java")).forEach(files::add);
        }
        var errors = new DiagnosticCollector<JavaFileObject>();
        try (var mgr = compiler.getStandardFileManager(errors, null, StandardCharsets.UTF_8)) {
            JavacTask task = (JavacTask) compiler.getTask(null, mgr, errors, List.of("-proc:none"),
                    null, mgr.getJavaFileObjectsFromPaths(files));
            var positions = Trees.instance(task).getSourcePositions();
            for (var unit : task.parse()) new DialogStrings(unit, positions).scan(unit, null);
            for (var d : errors.getDiagnostics()) if (d.getKind() == Diagnostic.Kind.ERROR)
                throw new IllegalArgumentException(d.toString());
        }
    }
}
