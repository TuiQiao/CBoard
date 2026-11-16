package org.cboard.services;

import org.cboard.dao.DatasetDao;
import org.cboard.dao.DatasourceDao;
import org.cboard.dao.MenuDao;
import org.cboard.dao.WidgetDao;
import org.cboard.services.role.RolePermission;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Single place for the application's role/menu/resource permission checks.
 *
 * <p>Historically the same checks were duplicated in every *RoleService aspect and
 * some controllers bypassed them by calling DAOs directly. Keep the policy here so
 * new callers cannot accidentally grow a second, divergent implementation.</p>
 */
@Repository
public class PermissionService {

    @Value("${admin_user_id}")
    private String adminUserId;

    @Autowired
    private MenuDao menuDao;

    @Autowired
    private WidgetDao widgetDao;

    @Autowired
    private DatasetDao datasetDao;

    @Autowired
    private DatasourceDao datasourceDao;

    public boolean isAdmin(String userId) {
        return userId != null && userId.equals(adminUserId);
    }

    /**
     * All the supplied menu ids must be granted to the user. Admin implicitly has every menu.
     */
    public boolean hasMenus(String userId, Long... menuIds) {
        if (isAdmin(userId)) {
            return true;
        }
        if (userId == null) {
            return false;
        }
        List<Long> granted = menuDao.getMenuIdByUserRole(userId);
        if (granted == null) {
            return false;
        }
        for (Long menuId : menuIds) {
            if (!granted.contains(menuId)) {
                return false;
            }
        }
        return true;
    }

    public boolean canReadWidget(String userId, Long widgetId) {
        return widgetId != null
                && widgetDao.checkWidgetRole(userId, widgetId, RolePermission.PATTERN_READ) > 0;
    }

    public boolean canReadDataset(String userId, Long datasetId) {
        return datasetId != null
                && datasetDao.checkDatasetRole(userId, datasetId, RolePermission.PATTERN_READ) > 0;
    }

    public boolean canReadDatasource(String userId, Long datasourceId) {
        return datasourceId != null
                && datasourceDao.checkDatasourceRole(userId, datasourceId, RolePermission.PATTERN_READ) > 0;
    }
}
