package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.item.ItemSearchRequest;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeItem;
import com.yx.fridgebutler.entity.BizItemCategory;
import com.yx.fridgebutler.entity.BizItemUnit;
import com.yx.fridgebutler.entity.BizUnitType;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.BizItemAddRecordRepository;
import com.yx.fridgebutler.repository.BizItemCategoryRepository;
import com.yx.fridgebutler.repository.BizItemChangeRecordRepository;
import com.yx.fridgebutler.repository.BizItemTakeOutRecordRepository;
import com.yx.fridgebutler.repository.BizItemUnitRepository;
import com.yx.fridgebutler.repository.BizUnitTypeRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AchievementSettlementService;
import com.yx.fridgebutler.vo.item.ExpiringSummaryVO;
import com.yx.fridgebutler.vo.item.ItemVO;
import com.yx.fridgebutler.vo.item.TakeOutDailyStatisticsVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 物品查询路径测试：搜索、新鲜度排序、VO 名称解析、统计与临期汇总。
 * <p>重点覆盖排序分支、软删除引用的"未知"回退、空数据边界与认证守卫。</p>
 */
@ExtendWith(MockitoExtension.class)
class ItemServiceImplQueryTest {

    private static final Long USER_ID = 7L;
    private static final Long FRIDGE_ID = 20L;
    private static final String USERNAME = "item-query-tester";
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private BizFridgeItemRepository itemRepository;

    @Mock
    private SysUserRepository userRepository;

    @Mock
    private BizItemCategoryRepository categoryRepository;

    @Mock
    private BizItemUnitRepository unitRepository;

    @Mock
    private BizUnitTypeRepository unitTypeRepository;

    @Mock
    private BizItemTakeOutRecordRepository takeOutRecordRepository;

    @Mock
    private BizItemAddRecordRepository addRecordRepository;

    @Mock
    private BizItemChangeRecordRepository changeRecordRepository;

    @Mock
    private AchievementSettlementService achievementSettlementService;

    @InjectMocks
    private ItemServiceImpl itemService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(USERNAME, null, List.of()));
        SysUser user = SysUser.builder().id(USER_ID).username(USERNAME).build();
        lenient().when(userRepository.findByUsername(USERNAME)).thenReturn(Optional.of(user));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ======================== 搜索 ========================

    @Test
    void shouldSearchItemsInSpecifiedFridge() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID)));
        when(itemRepository.searchItemsByFridge_Id(eq(FRIDGE_ID), eq("%牛奶%"), eq(3L), eq(5L), eq(100L),
                any(Sort.class)))
                .thenReturn(List.of(item(1L, "牛奶", "2", 3L, 5L)));
        when(categoryRepository.findAllById(any())).thenReturn(List.of(category(3L, "乳制品", false)));
        when(unitRepository.findAllById(any())).thenReturn(List.of(unit(5L, "盒", 100L, false)));
        when(unitTypeRepository.findAllById(any())).thenReturn(List.of(unitType(100L, "数量", false)));

        List<ItemVO> result = itemService.searchItems(
                new ItemSearchRequest("牛奶", 3L, 5L, 100L, FRIDGE_ID, "storedDate", "desc"));

        assertThat(result).hasSize(1);
        ItemVO vo = result.getFirst();
        assertThat(vo.getItemName()).isEqualTo("牛奶");
        assertThat(vo.getCategoryName()).isEqualTo("乳制品");
        assertThat(vo.getUnitName()).isEqualTo("盒");
        assertThat(vo.getUnitTypeName()).isEqualTo("数量");
        ArgumentCaptor<Sort> sortCaptor = ArgumentCaptor.forClass(Sort.class);
        verify(itemRepository).searchItemsByFridge_Id(eq(FRIDGE_ID), eq("%牛奶%"), eq(3L), eq(5L), eq(100L),
                sortCaptor.capture());
        assertThat(sortCaptor.getValue().getOrderFor("storedDate").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void shouldSearchItemsAcrossAllUserFridges() {
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), eq(Sort.unsorted())))
                .thenReturn(List.of(fridge(20L), fridge(21L)));
        when(itemRepository.searchItems(eq(List.of(20L, 21L)), eq(""), isNull(), isNull(), isNull(),
                any(Sort.class)))
                .thenReturn(List.of(item(1L, "牛奶", "2", 3L, 5L)));
        when(categoryRepository.findAllById(any())).thenReturn(List.of(category(3L, "乳制品", false)));
        when(unitRepository.findAllById(any())).thenReturn(List.of(unit(5L, "盒", 100L, false)));
        when(unitTypeRepository.findAllById(any())).thenReturn(List.of(unitType(100L, "数量", false)));

        List<ItemVO> result = itemService.searchItems(
                new ItemSearchRequest(null, null, null, null, null, "storedDate", "desc"));

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getItemName()).isEqualTo("牛奶");
        assertThat(result.getFirst().getCategoryName()).isEqualTo("乳制品");
    }

    @Test
    void shouldReturnEmptyWhenUserHasNoFridges() {
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), eq(Sort.unsorted())))
                .thenReturn(List.of());

        List<ItemVO> result = itemService.searchItems(
                new ItemSearchRequest(null, null, null, null, null, "storedDate", "desc"));

        assertThat(result).isEmpty();
        verify(itemRepository, never()).searchItems(any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldRejectSearchWhenFridgeNotOwned() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.searchItems(
                new ItemSearchRequest(null, null, null, null, FRIDGE_ID, "storedDate", "desc")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.fridgeNotFound().getMessage());
        verifyNoInteractions(itemRepository);
    }

    @Test
    void shouldRejectUnknownSortField() {
        assertThatThrownBy(() -> itemService.searchItems(
                new ItemSearchRequest(null, null, null, null, FRIDGE_ID, "price", "desc")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unknownSortField().getMessage());
        verifyNoInteractions(itemRepository, fridgeRepository);
    }

    @Test
    void shouldSortByItemNumAscendingIgnoringCase() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID)));
        when(itemRepository.searchItemsByFridge_Id(eq(FRIDGE_ID), eq(""), isNull(), isNull(), isNull(),
                any(Sort.class)))
                .thenReturn(List.of());

        itemService.searchItems(new ItemSearchRequest(null, null, null, null, FRIDGE_ID, "itemNum", "ASC"));

        ArgumentCaptor<Sort> sortCaptor = ArgumentCaptor.forClass(Sort.class);
        verify(itemRepository).searchItemsByFridge_Id(eq(FRIDGE_ID), eq(""), isNull(), isNull(), isNull(),
                sortCaptor.capture());
        assertThat(sortCaptor.getValue().getOrderFor("itemNum").getDirection())
                .isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void shouldDefaultToStoredDateDescendingWhenSortFieldMissing() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID)));
        when(itemRepository.searchItemsByFridge_Id(eq(FRIDGE_ID), eq(""), isNull(), isNull(), isNull(),
                any(Sort.class)))
                .thenReturn(List.of());

        itemService.searchItems(new ItemSearchRequest("   ", null, null, null, FRIDGE_ID, null, null));

        ArgumentCaptor<Sort> sortCaptor = ArgumentCaptor.forClass(Sort.class);
        verify(itemRepository).searchItemsByFridge_Id(eq(FRIDGE_ID), eq(""), isNull(), isNull(), isNull(),
                sortCaptor.capture());
        assertThat(sortCaptor.getValue().getOrderFor("storedDate").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    // ======================== 新鲜度排序 ========================

    @Test
    void shouldSortByFreshnessAscendingWithUncomputableItemsLast() {
        LocalDate today = today();
        List<BizFridgeItem> items = List.of(
                datedItem(1L, "新鲜", "1", today, 10),
                datedItem(2L, "无日期", "1", null, null),
                datedItem(3L, "已过期", "1", today.minusDays(12), 10),
                datedItem(4L, "长保质期", "1", today, 60),
                datedItem(5L, "临期", "1", today.minusDays(8), 10));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID)));
        when(itemRepository.searchItemsByFridge_Id(eq(FRIDGE_ID), eq(""), isNull(), isNull(), isNull(),
                any(Sort.class)))
                .thenReturn(items);

        List<ItemVO> result = itemService.searchItems(
                new ItemSearchRequest(null, null, null, null, FRIDGE_ID, "freshness", "asc"));

        assertThat(result).extracting(ItemVO::getItemName)
                .containsExactly("已过期", "临期", "新鲜", "无日期", "长保质期");
        ArgumentCaptor<Sort> sortCaptor = ArgumentCaptor.forClass(Sort.class);
        verify(itemRepository).searchItemsByFridge_Id(eq(FRIDGE_ID), eq(""), isNull(), isNull(), isNull(),
                sortCaptor.capture());
        assertThat(sortCaptor.getValue().isUnsorted()).isTrue();
    }

    @Test
    void shouldSortByFreshnessDescendingWithUncomputableItemsLast() {
        LocalDate today = today();
        List<BizFridgeItem> items = List.of(
                datedItem(1L, "新鲜", "1", today, 10),
                datedItem(2L, "无日期", "1", null, null),
                datedItem(3L, "已过期", "1", today.minusDays(12), 10),
                datedItem(4L, "长保质期", "1", today, 60),
                datedItem(5L, "临期", "1", today.minusDays(8), 10));
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID)));
        when(itemRepository.searchItemsByFridge_Id(eq(FRIDGE_ID), eq(""), isNull(), isNull(), isNull(),
                any(Sort.class)))
                .thenReturn(items);

        List<ItemVO> result = itemService.searchItems(
                new ItemSearchRequest(null, null, null, null, FRIDGE_ID, "freshness", "desc"));

        assertThat(result).extracting(ItemVO::getItemName)
                .containsExactly("新鲜", "临期", "已过期", "无日期", "长保质期");
    }

    // ======================== VO 名称解析 ========================

    @Test
    void shouldResolveNamesWithUnknownFallbackForDeletedReferences() {
        BizFridgeItem active = item(1L, "牛奶", "2", 3L, 5L);
        active.setCreateTime(Instant.parse("2026-12-09T00:00:00Z"));
        active.setUpdateTime(Instant.parse("2026-12-09T01:30:00Z"));
        BizFridgeItem deletedRefs = item(2L, "酸奶", "1", 4L, 6L);
        BizFridgeItem noRefs = item(3L, "白水", "1", null, null);
        BizFridgeItem deletedType = item(4L, "矿泉水", "1", 3L, 7L);

        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(FRIDGE_ID, USER_ID))
                .thenReturn(Optional.of(fridge(FRIDGE_ID)));
        when(itemRepository.searchItemsByFridge_Id(eq(FRIDGE_ID), eq(""), isNull(), isNull(), isNull(),
                any(Sort.class)))
                .thenReturn(List.of(active, deletedRefs, noRefs, deletedType));
        when(categoryRepository.findAllById(any())).thenReturn(List.of(
                category(3L, "乳制品", false),
                category(4L, "零食", true)));
        when(unitRepository.findAllById(any())).thenReturn(List.of(
                unit(5L, "盒", 100L, false),
                unit(6L, "袋", 101L, true),
                unit(7L, "箱", 101L, false)));
        when(unitTypeRepository.findAllById(any())).thenReturn(List.of(
                unitType(100L, "数量", false),
                unitType(101L, "重量", true)));

        List<ItemVO> result = itemService.searchItems(
                new ItemSearchRequest(null, null, null, null, FRIDGE_ID, "storedDate", "desc"));

        assertThat(result).hasSize(4);

        ItemVO activeVo = result.get(0);
        assertThat(activeVo.getCategoryName()).isEqualTo("乳制品");
        assertThat(activeVo.getUnitName()).isEqualTo("盒");
        assertThat(activeVo.getUnitTypeId()).isEqualTo(100L);
        assertThat(activeVo.getUnitTypeName()).isEqualTo("数量");
        assertThat(activeVo.getCreateTime()).isEqualTo("2026-12-09 08:00:00");
        assertThat(activeVo.getUpdateTime()).isEqualTo("2026-12-09 09:30:00");

        ItemVO deletedRefsVo = result.get(1);
        assertThat(deletedRefsVo.getCategoryName()).isEqualTo("未知");
        assertThat(deletedRefsVo.getUnitName()).isEqualTo("未知");
        assertThat(deletedRefsVo.getUnitTypeId()).isNull();
        assertThat(deletedRefsVo.getUnitTypeName()).isEqualTo("未知");
        assertThat(deletedRefsVo.getCreateTime()).isNull();

        ItemVO noRefsVo = result.get(2);
        assertThat(noRefsVo.getCategoryName()).isNull();
        assertThat(noRefsVo.getUnitName()).isNull();
        assertThat(noRefsVo.getUnitTypeId()).isNull();
        assertThat(noRefsVo.getUnitTypeName()).isNull();

        ItemVO deletedTypeVo = result.get(3);
        assertThat(deletedTypeVo.getUnitName()).isEqualTo("箱");
        assertThat(deletedTypeVo.getUnitTypeId()).isEqualTo(101L);
        assertThat(deletedTypeVo.getUnitTypeName()).isEqualTo("未知");
    }

    // ======================== 统计与临期汇总 ========================

    @Test
    void shouldReturnThirtyDayAddStatisticsWithZeroFill() {
        LocalDate today = today();
        when(addRecordRepository.countDailyByOperator_IdAndTimeRange(eq(USER_ID), eq(FRIDGE_ID),
                any(Instant.class)))
                .thenReturn(List.<Object[]>of(
                        new Object[]{today.minusDays(1).toString(), 3L},
                        new Object[]{today.toString(), 1L}));

        List<TakeOutDailyStatisticsVO> result = itemService.getRecent30DaysAddStatistics(FRIDGE_ID);

        assertThat(result).hasSize(30);
        assertThat(result.getFirst().getCount()).isZero();
        assertThat(result.get(result.size() - 2).getCount()).isEqualTo(3L);
        assertThat(result.getLast().getCount()).isEqualTo(1L);
        assertThat(result.getLast().getDate()).isEqualTo(today.toString());
    }

    @Test
    void shouldReturnZeroAddStatisticsWhenNoRecords() {
        when(addRecordRepository.countDailyByOperator_IdAndTimeRange(eq(USER_ID), isNull(),
                any(Instant.class)))
                .thenReturn(List.of());

        List<TakeOutDailyStatisticsVO> result = itemService.getRecent30DaysAddStatistics(null);

        assertThat(result).hasSize(30);
        assertThat(result).allSatisfy(vo -> assertThat(vo.getCount()).isZero());
    }

    @Test
    void shouldReturnZeroSummaryWhenUserHasNoFridges() {
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), eq(Sort.unsorted())))
                .thenReturn(List.of());

        ExpiringSummaryVO result = itemService.getExpiringSummary();

        assertThat(result.getExpiredCount()).isZero();
        assertThat(result.getExpiringCount()).isZero();
        assertThat(result.getTotalExpiring()).isZero();
        verifyNoInteractions(itemRepository);
    }

    // ======================== 认证守卫 ========================

    @Test
    void shouldRejectWhenAuthenticationMissing() {
        SecurityContextHolder.clearContext();

        assertThatThrownBy(() -> itemService.listItemCategories())
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.authFailed().getMessage());
        verifyNoInteractions(categoryRepository);
    }

    // ======================== 测试夹具 ========================

    private static LocalDate today() {
        return LocalDate.now(SHANGHAI);
    }

    private BizFridge fridge(Long id) {
        return BizFridge.builder().id(id).build();
    }

    private BizItemCategory category(Long id, String name, boolean deleted) {
        return BizItemCategory.builder().id(id).categoryName(name).isDeleted(deleted).build();
    }

    private BizItemUnit unit(Long id, String name, Long unitTypeId, boolean deleted) {
        BizItemUnit unit = BizItemUnit.builder().id(id).unitName(name).isDeleted(deleted).build();
        unit.setUnitTypeId(unitTypeId);
        return unit;
    }

    private BizUnitType unitType(Long id, String name, boolean deleted) {
        return BizUnitType.builder().id(id).unitTypeName(name).isDeleted(deleted).build();
    }

    private BizFridgeItem item(Long id, String name, String itemNum, Long categoryId, Long unitId) {
        BizFridgeItem item = BizFridgeItem.builder()
                .id(id)
                .itemName(name)
                .itemNum(new BigDecimal(itemNum))
                .isDeleted(false)
                .build();
        item.setFridgeId(FRIDGE_ID);
        item.setCategoryId(categoryId);
        item.setItemUnitId(unitId);
        return item;
    }

    private BizFridgeItem datedItem(Long id, String name, String itemNum,
                                    LocalDate productionDate, Integer shelfLifeDays) {
        BizFridgeItem item = BizFridgeItem.builder()
                .id(id)
                .itemName(name)
                .itemNum(new BigDecimal(itemNum))
                .productionDate(productionDate)
                .shelfLifeDays(shelfLifeDays)
                .isDeleted(false)
                .build();
        item.setFridgeId(FRIDGE_ID);
        item.setItemUnitId(5L);
        return item;
    }
}
