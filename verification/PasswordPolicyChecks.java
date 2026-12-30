import com.dukanKhataBackend.demo.common.exception.BusinessException;
import com.dukanKhataBackend.demo.security.NewPasswordPolicy;

public class PasswordPolicyChecks {
    static int count;
    static void check(String input, boolean valid) {
        count++;
        try {
            NewPasswordPolicy.requireValid(input);
            if (!valid) throw new AssertionError("Unexpected acceptance at check " + count);
        } catch (BusinessException e) {
            if (valid || !e.getMessage().equals(NewPasswordPolicy.violation(input)))
                throw new AssertionError("Unexpected result at check " + count);
        }
    }

    public static void main(String[] args) {
        check(null,false);
        check("",false);
        check(" ".repeat(20),false);
        check("ab".repeat(3)+"c",false);
        check("ab".repeat(4),true);
        check("ab".repeat(7),true);
        check("12345678",false);
        check("PASSWORD",false);
        check("ab".repeat(36),true);
        check("ab".repeat(36)+"c",false);
        check("अआ".repeat(12),true);
        check("अआ".repeat(12)+"अ",false);
        check("🐱🐶".repeat(3)+"🐦",false);
        check("🐱🐶".repeat(4),true);
        check("🐱🐶".repeat(9),true);
        check("🐱🐶".repeat(9)+"a",false);
        check("PASSWORD12345678",false);
        check("  DukaanKhata@123 ",false);
        check("a".repeat(18),false);
        check("sample phrase for a test",true);
        check("sample phrase for a test"+(char)0,false);
        check("sample phrase for a test"+(char)0xD800,false);
        System.out.println("Passed "+count+" password policy checks");
    }
}
