import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** 在项目根目录用 JDK 11+ 启动。明确写入 UTF-8 文件名，防止解压后找不到中文 XLS。 */
public class SourceZip {
    public static void main(String[] args) throws IOException {
        Path target = Path.of(args.length == 0 ? "../feima-source.zip" : args[0]);
        try (ZipOutputStream zip = new ZipOutputStream(
                Files.newOutputStream(target, StandardOpenOption.CREATE_NEW), StandardCharsets.UTF_8)) {
            for (String file : List.of(".gitignore", ".gitattributes", "README.md", "server.properties",
                    "lib/jxl-2.6.10.jar", "lib/openpdf-1.3.45.jar", "lib/mysql-connector-j-8.4.0.jar")) {
                add(zip, Path.of(file));
            }
            for (String script : List.of("compile", "demo", "run_client", "run_hospital", "run_server", "run_test")) {
                add(zip, Path.of(script + ".sh"));
                add(zip, Path.of(script + ".bat"));
            }
            for (String folder : List.of("src", "tools", "sql", "examples", "docs")) {
                try (Stream<Path> files = Files.walk(Path.of(folder))) {
                    for (Path file : files.filter(Files::isRegularFile).sorted().toArray(Path[]::new)) {
                        String name = file.getFileName().toString();
                        if (!name.startsWith(".") && name.matches(".*\\.(java|sql|xls|md|png)")) add(zip, file);
                    }
                }
            }
        }
        System.out.println("已生成 " + target.toAbsolutePath().normalize());
    }

    private static void add(ZipOutputStream zip, Path path) throws IOException {
        zip.putNextEntry(new ZipEntry("feima/" + path.toString().replace('\\', '/')));
        Files.copy(path, zip);
        zip.closeEntry();
    }
}
