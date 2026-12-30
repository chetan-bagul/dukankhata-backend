import com.dukanKhataBackend.demo.modules.inventory.calculation.*;
import static com.dukanKhataBackend.demo.modules.ingredient.enums.BaseUnit.*;
import java.math.BigDecimal;
import static java.math.BigDecimal.*;

public class SplitStockChecks {
    static void equal(BigDecimal expected, BigDecimal actual) {
        if (expected.compareTo(actual) != 0) throw new AssertionError(expected+" vs "+actual);
    }
    public static void main(String[] args) {
        var engine = new StockCalculationEngine(new InventoryQuantityCalculator(),new InventoryCostCalculator());
        var receipt = engine.calculateStockIn(ZERO,ZERO,valueOf(3),TEN,PIECE);
        var avg = receipt.averageUnitCostAfter();
        var preview = new StockIssuePreview(engine);
        var result = receipt;
        for (long paise : new long[]{333,334,333}) {
            var expected = valueOf(paise,2);
            equal(expected,preview.issue(5, valueOf(3),avg,ONE,PIECE));
            result = engine.calculateStockOut(result.quantityAfter(),avg,ONE,PIECE);
            equal(expected,result.movementValue());
            System.out.println("Allocated "+result.movementValue()+", remaining "+result.inventoryValueAfter());
        }
        equal(ZERO,result.inventoryValueAfter());
        equal(TEN,engine.calculateStockOut(valueOf(3),avg,valueOf(3),PIECE).movementValue());
        equal(valueOf(333,2), preview.issue(6,valueOf(3),avg,ONE,PIECE));
        equal(valueOf(334,2), preview.issue(6,valueOf(3),avg,ONE,PIECE));
        equal(valueOf(333,2), new StockIssuePreview(engine).issue(6,valueOf(3),avg,ONE,PIECE));
        // A shortage is estimated in the preview but posting must reject it.
        equal(avg.multiply(TEN), preview.issue(6,valueOf(3),avg,TEN,PIECE));
        int cases=0;
        for (int n=2; n<=80; n++) {
            for (int cents : new int[]{1,2,3,49,100,999,1000,12500,54321}) {
                for (int batch : new int[]{1,2,7,19,80}) {
                    var total=valueOf(cents,2);
                    var item=engine.calculateStockIn(ZERO,ZERO,valueOf(n),total,PIECE);
                    var sum=ZERO;
                    for (int left=n; left>0; left-=batch) {
                        item=engine.calculateStockOut(item.quantityAfter(), item.averageUnitCostAfter(),
                                valueOf(Math.min(left,batch)), PIECE);
                        if (item.movementValue().signum()<0) throw new AssertionError();
                        sum=sum.add(item.movementValue());
                        equal(total,sum.add(item.inventoryValueAfter()));
                    }
                    equal(total,sum);
                    cases++;
                }
            }
        }
        var fractional=engine.calculateStockIn(ZERO,ZERO,new BigDecimal("0.375"),TEN,GRAM);
        var split=new StockIssuePreview(engine);
        for(long paise:new long[]{333,334,333}) {
            equal(valueOf(paise,2),split.issue(1,new BigDecimal("0.375"),
                    fractional.averageUnitCostAfter(),new BigDecimal("0.125"),GRAM));
        }
        System.out.println("PASS: "+cases+" split scenarios plus shared-stock and fractional checks");
    }
}
