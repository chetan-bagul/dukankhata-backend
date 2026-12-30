import com.dukanKhataBackend.demo.modules.operations.ReadWindow;
import com.dukanKhataBackend.demo.common.exception.BusinessException;
import java.time.LocalDate;
import java.util.stream.IntStream;

public class ReadChecks {
    private static int checks;
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Check " + checks);
        checks++;
    }
    private static void reject(Runnable action) {
        try { action.run(); throw new AssertionError("Expected rejection"); }
        catch (BusinessException expected) { checks++; }
    }
    public static void main(String[] args) {
        var end = LocalDate.of(2026,12,28);
        check(ReadWindow.dates(null,null,end).from().equals(end.minusDays(29)));
        check(ReadWindow.dates(end.minusDays(365),end,end).to().equals(end));
        reject(()->ReadWindow.dates(end.minusDays(366),end,end));
        reject(()->ReadWindow.dates(end,end.minusDays(1),end));
        reject(()->ReadWindow.validate(0L,5));
        reject(()->ReadWindow.validate(null,101));
        reject(()->ReadWindow.validate(1L,0));
        for(int n=1;n<=100;n++) {
            var data=IntStream.rangeClosed(0,n).map(i->101-i).boxed().toList();
            var first=ReadWindow.page(data,n,Integer::longValue);
            check(first.content().size()==n && first.hasMore());
            check(first.nextCursor()==102L-n);
            var last=ReadWindow.page(data.subList(n,n+1),n,Integer::longValue);
            check(last.nextCursor()==null && last.content().size()==1);
        }
        System.out.println("PASS: "+checks+" pagination and range assertions");
    }
}
