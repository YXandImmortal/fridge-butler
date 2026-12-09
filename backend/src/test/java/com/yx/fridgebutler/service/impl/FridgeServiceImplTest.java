package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.fridge.FridgeCreateRequest;
import com.yx.fridgebutler.dto.fridge.FridgeSearchRequest;
import com.yx.fridgebutler.dto.fridge.FridgeUpdateRequest;
import com.yx.fridgebutler.entity.BizFridge;
import com.yx.fridgebutler.entity.BizFridgeType;
import com.yx.fridgebutler.entity.SysUser;
import com.yx.fridgebutler.enums.BadgeTriggerType;
import com.yx.fridgebutler.exception.BusinessException;
import com.yx.fridgebutler.repository.BizFridgeItemRepository;
import com.yx.fridgebutler.repository.BizFridgeRepository;
import com.yx.fridgebutler.repository.BizFridgeTypeRepository;
import com.yx.fridgebutler.repository.SysUserRepository;
import com.yx.fridgebutler.service.AchievementSettlementService;
import com.yx.fridgebutler.vo.fridge.FridgeCreateResultVO;
import com.yx.fridgebutler.vo.fridge.FridgeVO;
import com.yx.fridgebutler.vo.gamification.AchievementSettlementResult;
import com.yx.fridgebutler.vo.gamification.BadgeUnlockInfo;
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

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FridgeServiceImplTest {

    private static final Long USER_ID = 7L;
    private static final String USERNAME = "fridge-tester";
    private static final Instant BASE_TIME = Instant.parse("2026-12-09T00:00:00Z");

    @Mock
    private BizFridgeRepository fridgeRepository;

    @Mock
    private SysUserRepository userRepository;

    @Mock
    private BizFridgeItemRepository itemRepository;

    @Mock
    private BizFridgeTypeRepository fridgeTypeRepository;

    @Mock
    private AchievementSettlementService achievementSettlementService;

    @InjectMocks
    private FridgeServiceImpl fridgeService;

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

    @Test
    void shouldListFridgesWithDefaultFirstAndCompleteViewData() {
        BizFridge normal = fridge(1L, "客厅冰箱", false, null);
        BizFridge defaultFridge = fridge(2L, "厨房冰箱", true, 10L);
        when(fridgeRepository.findByOwner_IdAndIsDeletedFalse(eq(USER_ID), any(Sort.class)))
                .thenReturn(List.of(normal, defaultFridge));
        when(itemRepository.countByFridge_IdAndIsDeletedFalse(1L)).thenReturn(1L);
        when(itemRepository.countByFridge_IdAndIsDeletedFalse(2L)).thenReturn(2L);
        when(fridgeTypeRepository.findByIdAndIsDeletedFalse(10L)).thenReturn(Optional.of(
                BizFridgeType.builder().id(10L).typeName("家用冰箱").build()));

        List<FridgeVO> result = fridgeService.listMyFridges();

        assertThat(result).extracting(FridgeVO::getId).containsExactly(2L, 1L);
        FridgeVO first = result.getFirst();
        assertThat(first.getItemCount()).isEqualTo(2);
        assertThat(first.getFridgeTypeName()).isEqualTo("家用冰箱");
        assertThat(first.getCreateTime()).isEqualTo("2026-12-09 08:00:00");
        ArgumentCaptor<Sort> sortCaptor = ArgumentCaptor.forClass(Sort.class);
        verify(fridgeRepository).findByOwner_IdAndIsDeletedFalse(eq(USER_ID), sortCaptor.capture());
        assertThat(sortCaptor.getValue().getOrderFor("createTime").getDirection())
                .isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void shouldRejectFridgeDetailOutsideCurrentOwner() {
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(99L, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> fridgeService.getFridgeDetail(99L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.fridgeNotFound().getMessage());
    }

    @Test
    void shouldCreateDefaultFridgeAndReturnBadgeRewards() {
        FridgeCreateRequest request = createRequest("厨房冰箱", true);
        when(fridgeRepository.existsByFridgeNameAndOwner_IdAndIsDeletedFalse("厨房冰箱", USER_ID))
                .thenReturn(false);
        when(fridgeRepository.save(any(BizFridge.class))).thenAnswer(invocation -> {
            BizFridge saved = invocation.getArgument(0);
            saved.setId(42L);
            return saved;
        });
        BadgeUnlockInfo badge = BadgeUnlockInfo.builder().code("FIRST_FRIDGE").expReward(20).build();
        when(achievementSettlementService.settleBadgesOnly(eq(USER_ID), anyList()))
                .thenReturn(AchievementSettlementResult.builder()
                        .expGained(20)
                        .leveledUp(true)
                        .currentLevel(3)
                        .badgesUnlocked(List.of(badge))
                        .build());

        FridgeCreateResultVO result = fridgeService.createFridge(request);

        assertThat(result.getFridgeId()).isEqualTo(42L);
        assertThat(result.getExpGained()).isEqualTo(20);
        assertThat(result.isLeveledUp()).isTrue();
        assertThat(result.getCurrentLevel()).isEqualTo(3);
        assertThat(result.getBadgesUnlocked()).containsExactly(badge);
        ArgumentCaptor<BizFridge> fridgeCaptor = ArgumentCaptor.forClass(BizFridge.class);
        verify(fridgeRepository).save(fridgeCaptor.capture());
        BizFridge saved = fridgeCaptor.getValue();
        assertThat(saved.getOwnerId()).isEqualTo(USER_ID);
        assertThat(saved.getIsDefault()).isTrue();
        assertThat(saved.getStatus()).isTrue();
        assertThat(saved.getIsDeleted()).isFalse();
        assertThat(saved.getCreateTime()).isNotNull();
        assertThat(saved.getUpdateTime()).isNotNull();
        verify(fridgeRepository).unsetDefaultByOwner_Id(USER_ID);
        verify(achievementSettlementService).settleBadgesOnly(eq(USER_ID), argThat(triggers ->
                triggers.size() == 1
                        && triggers.getFirst().triggerType() == BadgeTriggerType.CREATE_FRIDGE));
    }

    @Test
    void shouldCreateNonDefaultFridgeWhenDefaultFlagIsNull() {
        FridgeCreateRequest request = createRequest("备用冰箱", null);
        when(fridgeRepository.existsByFridgeNameAndOwner_IdAndIsDeletedFalse("备用冰箱", USER_ID))
                .thenReturn(false);
        when(fridgeRepository.save(any(BizFridge.class))).thenAnswer(invocation -> {
            BizFridge saved = invocation.getArgument(0);
            saved.setId(43L);
            return saved;
        });
        when(achievementSettlementService.settleBadgesOnly(eq(USER_ID), anyList()))
                .thenReturn(emptySettlement());

        FridgeCreateResultVO result = fridgeService.createFridge(request);

        assertThat(result.getFridgeId()).isEqualTo(43L);
        ArgumentCaptor<BizFridge> fridgeCaptor = ArgumentCaptor.forClass(BizFridge.class);
        verify(fridgeRepository).save(fridgeCaptor.capture());
        assertThat(fridgeCaptor.getValue().getIsDefault()).isFalse();
        verify(fridgeRepository, never()).unsetDefaultByOwner_Id(USER_ID);
    }

    @Test
    void shouldRejectDuplicateNameWithoutCreatingOrSettlingRewards() {
        FridgeCreateRequest request = createRequest("厨房冰箱", false);
        when(fridgeRepository.existsByFridgeNameAndOwner_IdAndIsDeletedFalse("厨房冰箱", USER_ID))
                .thenReturn(true);

        assertThatThrownBy(() -> fridgeService.createFridge(request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.fridgeNameExists().getMessage());
        verify(fridgeRepository, never()).save(any(BizFridge.class));
        verifyNoInteractions(achievementSettlementService);
    }

    @Test
    void shouldUpdateFridgeAndResetOtherDefaultsOnlyWhenNeeded() {
        BizFridge existing = fridge(5L, "旧名称", false, null);
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(5L, USER_ID))
                .thenReturn(Optional.of(existing));
        when(fridgeRepository.existsByFridgeNameAndOwner_IdAndIsDeletedFalse("新名称", USER_ID))
                .thenReturn(false);
        FridgeUpdateRequest request = FridgeUpdateRequest.builder()
                .id(5)
                .fridgeName("新名称")
                .isDefault(true)
                .fridgeAddress("新地址")
                .remark("新备注")
                .totalCapacity(400)
                .fridgeTypeId(12L)
                .build();

        fridgeService.updateFridge(5L, request);

        assertThat(existing.getFridgeName()).isEqualTo("新名称");
        assertThat(existing.getFridgeAddress()).isEqualTo("新地址");
        assertThat(existing.getRemark()).isEqualTo("新备注");
        assertThat(existing.getTotalCapacity()).isEqualTo(400);
        assertThat(existing.getFridgeTypeId()).isEqualTo(12L);
        assertThat(existing.getIsDefault()).isTrue();
        assertThat(existing.getStatus()).isTrue();
        assertThat(existing.getUpdateTime()).isNotNull();
        verify(fridgeRepository).unsetDefaultByOwner_Id(USER_ID);
        verify(fridgeRepository).save(existing);
    }

    @Test
    void shouldRejectDuplicateNameOnUpdateWithoutSaving() {
        BizFridge existing = fridge(5L, "旧名称", false, null);
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(5L, USER_ID))
                .thenReturn(Optional.of(existing));
        when(fridgeRepository.existsByFridgeNameAndOwner_IdAndIsDeletedFalse("重复名称", USER_ID))
                .thenReturn(true);
        FridgeUpdateRequest request = FridgeUpdateRequest.builder()
                .id(5).fridgeName("重复名称").isDefault(false).build();

        assertThatThrownBy(() -> fridgeService.updateFridge(5L, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.updateFridgeNameExists().getMessage());
        verify(fridgeRepository, never()).unsetDefaultByOwner_Id(USER_ID);
        verify(fridgeRepository, never()).save(any(BizFridge.class));
    }

    @Test
    void shouldSoftDeleteOwnedFridge() {
        BizFridge existing = fridge(8L, "待删除冰箱", false, null);
        when(fridgeRepository.findByIdAndOwner_IdAndIsDeletedFalse(8L, USER_ID))
                .thenReturn(Optional.of(existing));

        fridgeService.deleteFridge(8L);

        assertThat(existing.getIsDeleted()).isTrue();
        assertThat(existing.getUpdateTime()).isNotNull();
        verify(fridgeRepository).save(existing);
    }

    @Test
    void shouldSearchWithWildcardSortAndDefaultFirst() {
        BizFridge normal = fridge(1L, "厨房小冰箱", false, null);
        BizFridge defaultFridge = fridge(2L, "厨房主冰箱", true, null);
        when(fridgeRepository.searchByKeyword(
                eq(USER_ID), eq("%厨房%"), eq(10L), any(Sort.class)))
                .thenReturn(List.of(normal, defaultFridge));
        FridgeSearchRequest request = new FridgeSearchRequest("厨房", "name", "asc", 10L);

        List<FridgeVO> result = fridgeService.searchFridges(request);

        assertThat(result).extracting(FridgeVO::getId).containsExactly(2L, 1L);
        ArgumentCaptor<Sort> sortCaptor = ArgumentCaptor.forClass(Sort.class);
        verify(fridgeRepository).searchByKeyword(
                eq(USER_ID), eq("%厨房%"), eq(10L), sortCaptor.capture());
        assertThat(sortCaptor.getValue().getOrderFor("fridgeName").getDirection())
                .isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void shouldRejectUnknownSearchSortFieldBeforeQuerying() {
        FridgeSearchRequest request = new FridgeSearchRequest(null, "unknown", "asc", null);

        assertThatThrownBy(() -> fridgeService.searchFridges(request))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unknownSortField().getMessage());
        verify(fridgeRepository, never()).searchByKeyword(
                eq(USER_ID), any(), any(), any(Sort.class));
    }

    @Test
    void shouldReturnDefaultFridgeOrNull() {
        BizFridge defaultFridge = fridge(2L, "默认冰箱", true, null);
        when(fridgeRepository.findByOwner_IdAndIsDefaultTrueAndIsDeletedFalse(USER_ID))
                .thenReturn(Optional.of(defaultFridge), Optional.empty());

        FridgeVO result = fridgeService.getDefaultFridge();
        FridgeVO missing = fridgeService.getDefaultFridge();

        assertThat(result.getId()).isEqualTo(2L);
        assertThat(missing).isNull();
    }

    @Test
    void shouldRejectUnauthenticatedRequestBeforeUserLookup() {
        SecurityContextHolder.clearContext();

        assertThatThrownBy(() -> fridgeService.getDefaultFridge())
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.authFailed().getMessage());
        verify(userRepository, never()).findByUsername(USERNAME);
    }

    private FridgeCreateRequest createRequest(String name, Boolean isDefault) {
        return new FridgeCreateRequest(name, "厨房", "测试备注", 10L, 300, isDefault);
    }

    private BizFridge fridge(Long id, String name, boolean isDefault, Long typeId) {
        BizFridge fridge = BizFridge.builder()
                .id(id)
                .fridgeName(name)
                .isDefault(isDefault)
                .fridgeAddress("测试地址")
                .remark("测试备注")
                .totalCapacity(300)
                .status(true)
                .isDeleted(false)
                .createTime(BASE_TIME)
                .updateTime(BASE_TIME)
                .build();
        fridge.setOwnerId(USER_ID);
        fridge.setFridgeTypeId(typeId);
        return fridge;
    }

    private AchievementSettlementResult emptySettlement() {
        return AchievementSettlementResult.builder()
                .badgesUnlocked(List.of())
                .build();
    }
}
