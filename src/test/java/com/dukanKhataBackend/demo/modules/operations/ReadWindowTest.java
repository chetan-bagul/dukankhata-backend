package com.dukanKhataBackend.demo.modules.operations;

import java.time.LocalDate;
import java.util.List;
import com.dukanKhataBackend.demo.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReadWindowTest {
    @Test void exclusiveCursorUsesLastReturnedId() {
        var page = ReadWindow.page(List.of(12L,7L,3L),2,Long::longValue);
        assertEquals(List.of(12L,7L),page.content());
        assertEquals(Long.valueOf(7),page.nextCursor());
        assertNull(ReadWindow.page(List.of(3L),1,Long::longValue).nextCursor());
    }
    @Test void rejectsUnboundedQueries() {
        var end = LocalDate.of(2026,12,28);
        assertEquals(end.minusDays(29),ReadWindow.dates(null,null,end).from());
        assertThrows(BusinessException.class,()->ReadWindow.dates(end.minusDays(366),end,end));
        assertThrows(BusinessException.class,()->ReadWindow.validate(null,101));
    }
}
