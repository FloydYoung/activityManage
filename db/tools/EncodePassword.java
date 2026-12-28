import com.xingong.activitymanage.framework.config.SecurityConfig;
import java.nio.charset.StandardCharsets;

// 仅由 bootstrap.py 在私有管道中调用，不经命令行传递口令。
public class EncodePassword {
    public static void main(String[] args) throws Exception {
        var encoder = new SecurityConfig(null, null, null, "").passwordEncoder();
        System.out.print(encoder.encode(new String(System.in.readAllBytes(), StandardCharsets.UTF_8)));
    }
}
