package com.yx.fridgebutler.service.impl;

import com.yx.fridgebutler.dto.category.ItemCategoryCreateRequest;
import com.yx.fridgebutler.dto.category.ItemCategoryUpdateRequest;
import com.yx.fridgebutler.dto.unit.ItemUnitCreateRequest;
import com.yx.fridgebutler.dto.unit.ItemUnitUpdateRequest;
import com.yx.fridgebutler.dto.unittype.UnitTypeCreateRequest;
import com.yx.fridgebutler.dto.unittype.UnitTypeUpdateRequest;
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
import com.yx.fridgebutler.vo.category.ItemCategoryVO;
import com.yx.fridgebutler.vo.unit.ItemUnitVO;
import com.yx.fridgebutler.vo.unit.type.UnitTypeVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 物品分类、单位与单位类型相关的业务分支测试。
 * <p>重点覆盖权限校验、系统默认数据保护、重名校验和级联软删除。</p>
 */
@ExtendWith(MockitoExtension.class)
class ItemServiceImplCategoryUnitTest {

    private static final Long USER_ID = 7L;
    private static final String USERNAME = "item-meta-tester";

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

    // ======================== 分类查询 ========================

    @Test
    void shouldListCategoriesWithCustomBeforeSystemDefault() {
        BizItemCategory systemDefault = category(1L, "蔬菜", null, true, false);
        BizItemCategory custom = category(2L, "我的零食", USER_ID, false, false);
        when(categoryRepository.findAllByOwner_IdOrSystemDefault(USER_ID))
                .thenReturn(List.of(systemDefault, custom));

        List<ItemCategoryVO> result = itemService.listItemCategories();

        assertThat(result).extracting(ItemCategoryVO::getId).containsExactly(2L, 1L);
        assertThat(result.getFirst().getCategoryName()).isEqualTo("我的零食");
        assertThat(result.getFirst().getIsSystemDefault()).isFalse();
        assertThat(result.getLast().getIsSystemDefault()).isTrue();
    }

    @Test
    void shouldReturnSystemDefaultCategoryDetail() {
        when(categoryRepository.findById(1L))
                .thenReturn(Optional.of(category(1L, "蔬菜", null, true, false)));

        ItemCategoryVO result = itemService.getItemCategory(1L);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getCategoryName()).isEqualTo("蔬菜");
        assertThat(result.getIsSystemDefault()).isTrue();
    }

    @Test
    void shouldReturnOwnCustomCategoryDetail() {
        when(categoryRepository.findById(2L))
                .thenReturn(Optional.of(category(2L, "我的零食", USER_ID, false, false)));

        ItemCategoryVO result = itemService.getItemCategory(2L);

        assertThat(result.getCategoryName()).isEqualTo("我的零食");
        assertThat(result.getIsSystemDefault()).isFalse();
    }

    @Test
    void shouldRejectCategoryDetailWhenMissing() {
        when(categoryRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.getItemCategory(99L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNotFound().getMessage());
    }

    @Test
    void shouldRejectDeletedCategoryDetail() {
        when(categoryRepository.findById(2L))
                .thenReturn(Optional.of(category(2L, "我的零食", USER_ID, false, true)));

        assertThatThrownBy(() -> itemService.getItemCategory(2L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNotFound().getMessage());
    }

    @Test
    void shouldRejectCategoryDetailOwnedByAnotherUser() {
        when(categoryRepository.findById(2L))
                .thenReturn(Optional.of(category(2L, "别人的零食", 99L, false, false)));

        assertThatThrownBy(() -> itemService.getItemCategory(2L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNotFound().getMessage());
    }

    // ======================== 分类新增 / 更新 / 删除 ========================

    @Test
    void shouldCreateCustomCategory() {
        when(categoryRepository.existsByCategoryNameAndOwner_IdAndIsDeletedFalse("零食", USER_ID)).thenReturn(false);
        when(categoryRepository.save(any(BizItemCategory.class))).thenAnswer(invocation -> {
            BizItemCategory saved = invocation.getArgument(0);
            saved.setId(50L);
            return saved;
        });

        Long id = itemService.createItemCategory(new ItemCategoryCreateRequest("零食"));

        assertThat(id).isEqualTo(50L);
        ArgumentCaptor<BizItemCategory> captor = ArgumentCaptor.forClass(BizItemCategory.class);
        verify(categoryRepository).save(captor.capture());
        BizItemCategory saved = captor.getValue();
        assertThat(saved.getCategoryName()).isEqualTo("零食");
        assertThat(saved.getOwnerId()).isEqualTo(USER_ID);
        assertThat(saved.getIsSystemDefault()).isFalse();
        assertThat(saved.getIsDeleted()).isFalse();
        assertThat(saved.getCreateTime()).isNotNull();
        assertThat(saved.getUpdateTime()).isNotNull();
    }

    @Test
    void shouldRejectDuplicateCategoryName() {
        when(categoryRepository.existsByCategoryNameAndOwner_IdAndIsDeletedFalse("零食", USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> itemService.createItemCategory(new ItemCategoryCreateRequest("零食")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNameExists().getMessage());
        verify(categoryRepository, never()).save(any(BizItemCategory.class));
    }

    @Test
    void shouldUpdateOwnCategoryName() {
        BizItemCategory existing = category(2L, "旧名称", USER_ID, false, false);
        when(categoryRepository.findByIdAndOwner_IdAndIsDeletedFalse(2L, USER_ID)).thenReturn(Optional.of(existing));
        when(categoryRepository.existsByCategoryNameAndOwner_IdAndIsDeletedFalse("新名称", USER_ID)).thenReturn(false);

        itemService.updateItemCategory(new ItemCategoryUpdateRequest(2L, "新名称"));

        assertThat(existing.getCategoryName()).isEqualTo("新名称");
        assertThat(existing.getUpdateTime()).isNotNull();
        verify(categoryRepository).save(existing);
    }

    @Test
    void shouldSkipDuplicateCheckWhenCategoryNameUnchanged() {
        BizItemCategory existing = category(2L, "零食", USER_ID, false, false);
        when(categoryRepository.findByIdAndOwner_IdAndIsDeletedFalse(2L, USER_ID)).thenReturn(Optional.of(existing));

        itemService.updateItemCategory(new ItemCategoryUpdateRequest(2L, "零食"));

        verify(categoryRepository, never())
                .existsByCategoryNameAndOwner_IdAndIsDeletedFalse(anyString(), anyLong());
        verify(categoryRepository).save(existing);
    }

    @Test
    void shouldRejectRenamingCategoryToExistingName() {
        BizItemCategory existing = category(2L, "旧名称", USER_ID, false, false);
        when(categoryRepository.findByIdAndOwner_IdAndIsDeletedFalse(2L, USER_ID)).thenReturn(Optional.of(existing));
        when(categoryRepository.existsByCategoryNameAndOwner_IdAndIsDeletedFalse("已存在", USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> itemService.updateItemCategory(new ItemCategoryUpdateRequest(2L, "已存在")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNameExists().getMessage());
        verify(categoryRepository, never()).save(any(BizItemCategory.class));
    }

    @Test
    void shouldRejectUpdatingCategoryNotOwned() {
        when(categoryRepository.findByIdAndOwner_IdAndIsDeletedFalse(2L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.updateItemCategory(new ItemCategoryUpdateRequest(2L, "新名称")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNotFound().getMessage());
    }

    @Test
    void shouldRejectEditingSystemDefaultCategory() {
        BizItemCategory systemDefault = category(1L, "蔬菜", USER_ID, true, false);
        when(categoryRepository.findByIdAndOwner_IdAndIsDeletedFalse(1L, USER_ID)).thenReturn(Optional.of(systemDefault));

        assertThatThrownBy(() -> itemService.updateItemCategory(new ItemCategoryUpdateRequest(1L, "改名")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNotEditable().getMessage());
        verify(categoryRepository, never()).save(any(BizItemCategory.class));
    }

    @Test
    void shouldSoftDeleteOwnCategory() {
        BizItemCategory existing = category(2L, "零食", USER_ID, false, false);
        when(categoryRepository.findByIdAndOwner_IdAndIsDeletedFalse(2L, USER_ID)).thenReturn(Optional.of(existing));

        itemService.deleteItemCategory(2L);

        assertThat(existing.getIsDeleted()).isTrue();
        assertThat(existing.getUpdateTime()).isNotNull();
        verify(categoryRepository).save(existing);
    }

    @Test
    void shouldRejectDeletingSystemDefaultCategory() {
        BizItemCategory systemDefault = category(1L, "蔬菜", USER_ID, true, false);
        when(categoryRepository.findByIdAndOwner_IdAndIsDeletedFalse(1L, USER_ID)).thenReturn(Optional.of(systemDefault));

        assertThatThrownBy(() -> itemService.deleteItemCategory(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNotEditable().getMessage());
        verify(categoryRepository, never()).save(any(BizItemCategory.class));
    }

    @Test
    void shouldRejectDeletingCategoryNotOwned() {
        when(categoryRepository.findByIdAndOwner_IdAndIsDeletedFalse(2L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.deleteItemCategory(2L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.categoryNotFound().getMessage());
    }

    // ======================== 单位查询 ========================

    @Test
    void shouldListUnitsWithTypeNamesAndUnknownFallback() {
        BizItemUnit withType = unit(5L, "盒", 100L, null, true, false);
        BizItemUnit withDeletedType = unit(6L, "袋", 101L, USER_ID, false, false);
        BizItemUnit withoutType = unit(7L, "个", null, USER_ID, false, false);
        when(unitRepository.findAllByOwner_IdOrSystemDefault(USER_ID))
                .thenReturn(List.of(withType, withDeletedType, withoutType));
        when(unitTypeRepository.findAllById(any())).thenReturn(List.of(
                unitType(100L, "数量", null, true, false),
                unitType(101L, "重量", null, true, true)));

        List<ItemUnitVO> result = itemService.listItemUnits();

        assertThat(result).extracting(ItemUnitVO::getUnitTypeName).containsExactly("数量", "未知", "未知");
        assertThat(result.getFirst().getUnitName()).isEqualTo("盒");
        assertThat(result.getFirst().getIsSystemDefault()).isTrue();
        assertThat(result.get(1).getUnitTypeId()).isEqualTo(101L);
        assertThat(result.getLast().getUnitTypeId()).isNull();
    }

    @Test
    void shouldListUnitTypes() {
        when(unitTypeRepository.findAllByOwner_IdOrSystemDefault(USER_ID)).thenReturn(List.of(
                unitType(100L, "数量", null, true, false),
                unitType(101L, "重量", USER_ID, false, false)));

        List<UnitTypeVO> result = itemService.listUnitTypes();

        assertThat(result).extracting(UnitTypeVO::getUnitTypeName).containsExactly("数量", "重量");
        assertThat(result.getFirst().getIsSystemDefault()).isTrue();
        assertThat(result.getLast().getIsSystemDefault()).isFalse();
    }

    // ======================== 单位类型新增 / 更新 / 删除 ========================

    @Test
    void shouldCreateCustomUnitType() {
        when(unitTypeRepository.existsByUnitTypeNameAndOwner_IdAndIsDeletedFalse("重量", USER_ID)).thenReturn(false);
        when(unitTypeRepository.save(any(BizUnitType.class))).thenAnswer(invocation -> {
            BizUnitType saved = invocation.getArgument(0);
            saved.setId(60L);
            return saved;
        });

        Long id = itemService.createUnitType(new UnitTypeCreateRequest("重量"));

        assertThat(id).isEqualTo(60L);
        ArgumentCaptor<BizUnitType> captor = ArgumentCaptor.forClass(BizUnitType.class);
        verify(unitTypeRepository).save(captor.capture());
        BizUnitType saved = captor.getValue();
        assertThat(saved.getUnitTypeName()).isEqualTo("重量");
        assertThat(saved.getOwnerId()).isEqualTo(USER_ID);
        assertThat(saved.getIsSystemDefault()).isFalse();
        assertThat(saved.getIsDeleted()).isFalse();
    }

    @Test
    void shouldRejectDuplicateUnitTypeName() {
        when(unitTypeRepository.existsByUnitTypeNameAndOwner_IdAndIsDeletedFalse("重量", USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> itemService.createUnitType(new UnitTypeCreateRequest("重量")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitTypeNameExists().getMessage());
        verify(unitTypeRepository, never()).save(any(BizUnitType.class));
    }

    @Test
    void shouldUpdateOwnUnitType() {
        BizUnitType existing = unitType(101L, "旧类型", USER_ID, false, false);
        when(unitTypeRepository.findByIdAndOwner_IdAndIsDeletedFalse(101L, USER_ID)).thenReturn(Optional.of(existing));
        when(unitTypeRepository.existsByUnitTypeNameAndOwner_IdAndIsDeletedFalse("新类型", USER_ID)).thenReturn(false);

        itemService.updateUnitType(new UnitTypeUpdateRequest(101L, "新类型"));

        assertThat(existing.getUnitTypeName()).isEqualTo("新类型");
        assertThat(existing.getUpdateTime()).isNotNull();
        verify(unitTypeRepository).save(existing);
    }

    @Test
    void shouldSkipDuplicateCheckWhenUnitTypeNameUnchanged() {
        BizUnitType existing = unitType(101L, "重量", USER_ID, false, false);
        when(unitTypeRepository.findByIdAndOwner_IdAndIsDeletedFalse(101L, USER_ID)).thenReturn(Optional.of(existing));

        itemService.updateUnitType(new UnitTypeUpdateRequest(101L, "重量"));

        verify(unitTypeRepository, never())
                .existsByUnitTypeNameAndOwner_IdAndIsDeletedFalse(anyString(), anyLong());
        verify(unitTypeRepository).save(existing);
    }

    @Test
    void shouldRejectRenamingUnitTypeToExistingName() {
        BizUnitType existing = unitType(101L, "旧类型", USER_ID, false, false);
        when(unitTypeRepository.findByIdAndOwner_IdAndIsDeletedFalse(101L, USER_ID)).thenReturn(Optional.of(existing));
        when(unitTypeRepository.existsByUnitTypeNameAndOwner_IdAndIsDeletedFalse("已存在", USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> itemService.updateUnitType(new UnitTypeUpdateRequest(101L, "已存在")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitTypeNameExists().getMessage());
        verify(unitTypeRepository, never()).save(any(BizUnitType.class));
    }

    @Test
    void shouldRejectUpdatingSystemDefaultUnitType() {
        BizUnitType systemDefault = unitType(100L, "数量", USER_ID, true, false);
        when(unitTypeRepository.findByIdAndOwner_IdAndIsDeletedFalse(100L, USER_ID)).thenReturn(Optional.of(systemDefault));

        assertThatThrownBy(() -> itemService.updateUnitType(new UnitTypeUpdateRequest(100L, "改名")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitTypeNotEditable().getMessage());
        verify(unitTypeRepository, never()).save(any(BizUnitType.class));
    }

    @Test
    void shouldRejectUpdatingUnitTypeNotOwned() {
        when(unitTypeRepository.findByIdAndOwner_IdAndIsDeletedFalse(101L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.updateUnitType(new UnitTypeUpdateRequest(101L, "新类型")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitTypeNotFound().getMessage());
    }

    @Test
    void shouldSoftDeleteUnitTypeAndRelatedUnits() {
        BizUnitType existing = unitType(101L, "重量", USER_ID, false, false);
        when(unitTypeRepository.findByIdAndOwner_IdAndIsDeletedFalse(101L, USER_ID)).thenReturn(Optional.of(existing));
        BizItemUnit customUnit = unit(6L, "袋", 101L, USER_ID, false, false);
        BizItemUnit systemUnit = unit(7L, "箱", 101L, null, true, false);
        when(unitRepository.findAllByUnitType_IdAndOwnerIdOrSystemDefault(101L, USER_ID))
                .thenReturn(List.of(customUnit, systemUnit));

        itemService.deleteUnitType(101L);

        assertThat(existing.getIsDeleted()).isTrue();
        assertThat(existing.getUpdateTime()).isNotNull();
        assertThat(customUnit.getIsDeleted()).isTrue();
        assertThat(customUnit.getUpdateTime()).isNotNull();
        assertThat(systemUnit.getIsDeleted()).isTrue();
        assertThat(systemUnit.getUpdateTime()).isNotNull();
        verify(unitTypeRepository).save(existing);
        verify(unitRepository).saveAll(List.of(customUnit, systemUnit));
    }

    @Test
    void shouldRejectDeletingSystemDefaultUnitType() {
        BizUnitType systemDefault = unitType(100L, "数量", USER_ID, true, false);
        when(unitTypeRepository.findByIdAndOwner_IdAndIsDeletedFalse(100L, USER_ID)).thenReturn(Optional.of(systemDefault));

        assertThatThrownBy(() -> itemService.deleteUnitType(100L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitTypeNotEditable().getMessage());
        verify(unitTypeRepository, never()).save(any(BizUnitType.class));
        verify(unitRepository, never()).saveAll(any());
    }

    @Test
    void shouldRejectDeletingUnitTypeNotOwned() {
        when(unitTypeRepository.findByIdAndOwner_IdAndIsDeletedFalse(101L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.deleteUnitType(101L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitTypeNotFound().getMessage());
    }

    // ======================== 单位新增 / 更新 / 删除 ========================

    @Test
    void shouldCreateCustomUnit() {
        when(unitTypeRepository.findById(100L)).thenReturn(Optional.of(unitType(100L, "数量", null, true, false)));
        when(unitRepository.existsByUnitNameAndOwner_IdAndIsDeletedFalse("盒", USER_ID)).thenReturn(false);
        when(unitRepository.save(any(BizItemUnit.class))).thenAnswer(invocation -> {
            BizItemUnit saved = invocation.getArgument(0);
            saved.setId(70L);
            return saved;
        });

        Long id = itemService.createItemUnit(new ItemUnitCreateRequest("盒", 100L));

        assertThat(id).isEqualTo(70L);
        ArgumentCaptor<BizItemUnit> captor = ArgumentCaptor.forClass(BizItemUnit.class);
        verify(unitRepository).save(captor.capture());
        BizItemUnit saved = captor.getValue();
        assertThat(saved.getUnitName()).isEqualTo("盒");
        assertThat(saved.getUnitTypeId()).isEqualTo(100L);
        assertThat(saved.getOwnerId()).isEqualTo(USER_ID);
        assertThat(saved.getIsSystemDefault()).isFalse();
        assertThat(saved.getIsDeleted()).isFalse();
    }

    @Test
    void shouldRejectCreateUnitWhenTypeMissing() {
        when(unitTypeRepository.findById(100L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.createItemUnit(new ItemUnitCreateRequest("盒", 100L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitTypeNotFound().getMessage());
        verify(unitRepository, never()).save(any(BizItemUnit.class));
    }

    @Test
    void shouldRejectCreateUnitWhenTypeDeleted() {
        when(unitTypeRepository.findById(100L)).thenReturn(Optional.of(unitType(100L, "数量", null, true, true)));

        assertThatThrownBy(() -> itemService.createItemUnit(new ItemUnitCreateRequest("盒", 100L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitTypeNotFound().getMessage());
        verify(unitRepository, never()).save(any(BizItemUnit.class));
    }

    @Test
    void shouldRejectCreateUnitWhenTypeOwnedByAnotherUser() {
        when(unitTypeRepository.findById(100L)).thenReturn(Optional.of(unitType(100L, "数量", 99L, false, false)));

        assertThatThrownBy(() -> itemService.createItemUnit(new ItemUnitCreateRequest("盒", 100L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitTypeNotFound().getMessage());
        verify(unitRepository, never()).save(any(BizItemUnit.class));
    }

    @Test
    void shouldRejectDuplicateUnitName() {
        when(unitTypeRepository.findById(100L)).thenReturn(Optional.of(unitType(100L, "数量", null, true, false)));
        when(unitRepository.existsByUnitNameAndOwner_IdAndIsDeletedFalse("盒", USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> itemService.createItemUnit(new ItemUnitCreateRequest("盒", 100L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitNameExists().getMessage());
        verify(unitRepository, never()).save(any(BizItemUnit.class));
    }

    @Test
    void shouldUpdateOwnUnit() {
        BizItemUnit existing = unit(5L, "旧单位", 100L, USER_ID, false, false);
        when(unitRepository.findByIdAndOwner_IdAndIsDeletedFalse(5L, USER_ID)).thenReturn(Optional.of(existing));
        when(unitTypeRepository.findById(101L)).thenReturn(Optional.of(unitType(101L, "重量", USER_ID, false, false)));
        when(unitRepository.existsByUnitNameAndOwner_IdAndIsDeletedFalse("新单位", USER_ID)).thenReturn(false);

        itemService.updateItemUnit(new ItemUnitUpdateRequest(5L, "新单位", 101L));

        assertThat(existing.getUnitName()).isEqualTo("新单位");
        assertThat(existing.getUnitTypeId()).isEqualTo(101L);
        assertThat(existing.getUpdateTime()).isNotNull();
        verify(unitRepository).save(existing);
    }

    @Test
    void shouldSkipDuplicateCheckWhenUnitNameUnchanged() {
        BizItemUnit existing = unit(5L, "盒", 100L, USER_ID, false, false);
        when(unitRepository.findByIdAndOwner_IdAndIsDeletedFalse(5L, USER_ID)).thenReturn(Optional.of(existing));
        when(unitTypeRepository.findById(100L)).thenReturn(Optional.of(unitType(100L, "数量", null, true, false)));

        itemService.updateItemUnit(new ItemUnitUpdateRequest(5L, "盒", 100L));

        verify(unitRepository, never()).existsByUnitNameAndOwner_IdAndIsDeletedFalse(anyString(), anyLong());
        verify(unitRepository).save(existing);
    }

    @Test
    void shouldRejectRenamingUnitToExistingName() {
        BizItemUnit existing = unit(5L, "旧单位", 100L, USER_ID, false, false);
        when(unitRepository.findByIdAndOwner_IdAndIsDeletedFalse(5L, USER_ID)).thenReturn(Optional.of(existing));
        when(unitTypeRepository.findById(100L)).thenReturn(Optional.of(unitType(100L, "数量", null, true, false)));
        when(unitRepository.existsByUnitNameAndOwner_IdAndIsDeletedFalse("已存在", USER_ID)).thenReturn(true);

        assertThatThrownBy(() -> itemService.updateItemUnit(new ItemUnitUpdateRequest(5L, "已存在", 100L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitNameExists().getMessage());
        verify(unitRepository, never()).save(any(BizItemUnit.class));
    }

    @Test
    void shouldRejectUpdatingSystemDefaultUnit() {
        BizItemUnit systemDefault = unit(5L, "盒", 100L, USER_ID, true, false);
        when(unitRepository.findByIdAndOwner_IdAndIsDeletedFalse(5L, USER_ID)).thenReturn(Optional.of(systemDefault));

        assertThatThrownBy(() -> itemService.updateItemUnit(new ItemUnitUpdateRequest(5L, "改名", 100L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitNotEditable().getMessage());
        verify(unitRepository, never()).save(any(BizItemUnit.class));
    }

    @Test
    void shouldRejectUpdatingUnitNotOwned() {
        when(unitRepository.findByIdAndOwner_IdAndIsDeletedFalse(5L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.updateItemUnit(new ItemUnitUpdateRequest(5L, "新单位", 100L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitNotFound().getMessage());
    }

    @Test
    void shouldRejectUpdatingUnitWhenTypeMissing() {
        BizItemUnit existing = unit(5L, "盒", 100L, USER_ID, false, false);
        when(unitRepository.findByIdAndOwner_IdAndIsDeletedFalse(5L, USER_ID)).thenReturn(Optional.of(existing));
        when(unitTypeRepository.findById(101L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.updateItemUnit(new ItemUnitUpdateRequest(5L, "盒", 101L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitTypeNotFound().getMessage());
        verify(unitRepository, never()).save(any(BizItemUnit.class));
    }

    @Test
    void shouldRejectUpdatingUnitWhenTypeDeleted() {
        BizItemUnit existing = unit(5L, "盒", 100L, USER_ID, false, false);
        when(unitRepository.findByIdAndOwner_IdAndIsDeletedFalse(5L, USER_ID)).thenReturn(Optional.of(existing));
        when(unitTypeRepository.findById(101L)).thenReturn(Optional.of(unitType(101L, "重量", USER_ID, false, true)));

        assertThatThrownBy(() -> itemService.updateItemUnit(new ItemUnitUpdateRequest(5L, "盒", 101L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitTypeNotFound().getMessage());
        verify(unitRepository, never()).save(any(BizItemUnit.class));
    }

    @Test
    void shouldRejectUpdatingUnitWhenTypeOwnedByAnotherUser() {
        BizItemUnit existing = unit(5L, "盒", 100L, USER_ID, false, false);
        when(unitRepository.findByIdAndOwner_IdAndIsDeletedFalse(5L, USER_ID)).thenReturn(Optional.of(existing));
        when(unitTypeRepository.findById(101L)).thenReturn(Optional.of(unitType(101L, "重量", 99L, false, false)));

        assertThatThrownBy(() -> itemService.updateItemUnit(new ItemUnitUpdateRequest(5L, "盒", 101L)))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitTypeNotFound().getMessage());
        verify(unitRepository, never()).save(any(BizItemUnit.class));
    }

    @Test
    void shouldSoftDeleteOwnUnit() {
        BizItemUnit existing = unit(5L, "盒", 100L, USER_ID, false, false);
        when(unitRepository.findByIdAndOwner_IdAndIsDeletedFalse(5L, USER_ID)).thenReturn(Optional.of(existing));

        itemService.deleteItemUnit(5L);

        assertThat(existing.getIsDeleted()).isTrue();
        assertThat(existing.getUpdateTime()).isNotNull();
        verify(unitRepository).save(existing);
    }

    @Test
    void shouldRejectDeletingSystemDefaultUnit() {
        BizItemUnit systemDefault = unit(5L, "盒", 100L, USER_ID, true, false);
        when(unitRepository.findByIdAndOwner_IdAndIsDeletedFalse(5L, USER_ID)).thenReturn(Optional.of(systemDefault));

        assertThatThrownBy(() -> itemService.deleteItemUnit(5L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitNotEditable().getMessage());
        verify(unitRepository, never()).save(any(BizItemUnit.class));
    }

    @Test
    void shouldRejectDeletingUnitNotOwned() {
        when(unitRepository.findByIdAndOwner_IdAndIsDeletedFalse(5L, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> itemService.deleteItemUnit(5L))
                .isInstanceOf(BusinessException.class)
                .hasMessage(BusinessException.unitNotFound().getMessage());
    }

    // ======================== 测试夹具 ========================

    private BizItemCategory category(Long id, String name, Long ownerId, boolean systemDefault, boolean deleted) {
        BizItemCategory category = BizItemCategory.builder()
                .id(id)
                .categoryName(name)
                .isSystemDefault(systemDefault)
                .isDeleted(deleted)
                .build();
        category.setOwnerId(ownerId);
        return category;
    }

    private BizItemUnit unit(Long id, String name, Long unitTypeId, Long ownerId,
                             boolean systemDefault, boolean deleted) {
        BizItemUnit unit = BizItemUnit.builder()
                .id(id)
                .unitName(name)
                .isSystemDefault(systemDefault)
                .isDeleted(deleted)
                .build();
        unit.setUnitTypeId(unitTypeId);
        unit.setOwnerId(ownerId);
        return unit;
    }

    private BizUnitType unitType(Long id, String name, Long ownerId, boolean systemDefault, boolean deleted) {
        BizUnitType unitType = BizUnitType.builder()
                .id(id)
                .unitTypeName(name)
                .isSystemDefault(systemDefault)
                .isDeleted(deleted)
                .build();
        unitType.setOwnerId(ownerId);
        return unitType;
    }
}
