package org.cboard.services;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.aspectj.lang.ProceedingJoinPoint;
import org.cboard.dao.BoardDao;
import org.cboard.dao.DatasetDao;
import org.cboard.dao.DatasourceDao;
import org.cboard.dao.MenuDao;
import org.cboard.dao.RoleDao;
import org.cboard.dao.UserDao;
import org.cboard.dao.WidgetDao;
import org.cboard.dto.User;
import org.cboard.dto.ViewDashboardBoard;
import org.cboard.dto.ViewDashboardWidget;
import org.cboard.pojo.DashboardBoard;
import org.cboard.pojo.DashboardDataset;
import org.cboard.pojo.DashboardRole;
import org.cboard.pojo.DashboardUser;
import org.cboard.pojo.DashboardWidget;
import org.cboard.services.role.BoardRoleService;
import org.cboard.services.role.ConfigRuleService;
import org.junit.Assert;
import org.junit.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Regression guards for broken-access-control issues. The pointcut tests use
 * AspectJProxyFactory deliberately: a unit test that calls the advice directly
 * would still pass after an aspect pointcut stops matching the target method.
 */
public class SecurityRulesTest {

    private static final String ADMIN = "1";

    @Test
    public void zeroRoleUserCannotDeleteUser() throws Throwable {
        RecordingAdminService target = new RecordingAdminService();
        AdminSerivce proxy = proxy(target, aspect("u2", Collections.emptyList(), null));

        ServiceStatus status = proxy.deleteUser("victim");

        Assert.assertFalse("deleteUser must not reach the service", target.deleteUserCalled);
        Assert.assertEquals("2", status.getStatus());
    }

    @Test
    public void adminCanDeleteUser() throws Throwable {
        RecordingAdminService target = new RecordingAdminService();
        AdminSerivce proxy = proxy(target, aspect(ADMIN, Collections.emptyList(), null));

        ServiceStatus status = proxy.deleteUser("victim");

        Assert.assertTrue(target.deleteUserCalled);
        Assert.assertEquals("1", status.getStatus());
    }

    @Test
    public void zeroRoleUserCannotDeleteAnyRole() throws Throwable {
        RecordingAdminService target = new RecordingAdminService();
        AdminSerivce proxy = proxy(target, aspect("u2", Collections.emptyList(), role("r1", "u2")));

        ServiceStatus status = proxy.deleteRole("r1");

        Assert.assertFalse("deleteRole must not reach the service", target.deleteRoleCalled);
        Assert.assertEquals("2", status.getStatus());
    }

    @Test
    public void roleManagerCanDeleteOwnRole() throws Throwable {
        RecordingAdminService target = new RecordingAdminService();
        AdminSerivce proxy = proxy(target, aspect("u2", menus(7L, 8L), role("r1", "u2")));

        ServiceStatus status = proxy.deleteRole("r1");

        Assert.assertTrue(target.deleteRoleCalled);
        Assert.assertEquals("1", status.getStatus());
    }

    @Test
    public void roleManagerCannotDeleteAnotherUsersRole() throws Throwable {
        RecordingAdminService target = new RecordingAdminService();
        AdminSerivce proxy = proxy(target, aspect("u2", menus(7L, 8L), role("r1", "u3")));

        ServiceStatus status = proxy.deleteRole("r1");

        Assert.assertFalse(target.deleteRoleCalled);
        Assert.assertEquals("2", status.getStatus());
    }

    @Test
    public void zeroRoleUserCannotListUsers() {
        boolean[] queried = {false};
        AdminSerivce service = adminService(
                stub(UserDao.class, (method, args) -> {
                    if ("getUserList".equals(method.getName())) {
                        queried[0] = true;
                        return Collections.singletonList(new DashboardUser());
                    }
                    return null;
                }),
                permissionService(Collections.emptyList()));

        List<?> users = service.getUserList("u2");

        Assert.assertTrue(users.isEmpty());
        Assert.assertFalse("getUserList must not be queried without menu 7/8", queried[0]);
    }

    @Test
    public void userAdminMenuCanListUsers() {
        AdminSerivce service = adminService(
                stub(UserDao.class, (method, args) -> {
                    if ("getUserList".equals(method.getName())) {
                        return Collections.singletonList(new DashboardUser());
                    }
                    return null;
                }),
                permissionService(menus(7L, 8L)));

        List<?> users = service.getUserList("u2");

        Assert.assertEquals(1, users.size());
    }

    @Test
    public void builtInAdminCannotBeDeleted() {
        boolean[] deleted = {false};
        AdminSerivce service = adminService(
                stub(UserDao.class, (method, args) -> {
                    if ("deleteUserById".equals(method.getName())) {
                        deleted[0] = true;
                    }
                    return 1;
                }),
                permissionService(Collections.emptyList()));

        ServiceStatus status = service.deleteUser(ADMIN);

        Assert.assertEquals("2", status.getStatus());
        Assert.assertFalse(deleted[0]);
    }

    @Test
    public void boardDataDoesNotLeakWidgetConfigWithoutWidgetGrant() throws Throwable {
        DashboardBoard board = new DashboardBoard();
        board.setId(1L);
        board.setName("board");
        board.setLayout("{\"rows\":[{\"widgets\":[{\"widgetId\":5,\"widget\":{\"id\":5,\"name\":\"w\",\"categoryName\":\"c\",\"data\":{\"datasetId\":1}}}]}]}");
        board.setCreateTime(new Timestamp(0));
        board.setUpdateTime(new Timestamp(0));
        ViewDashboardBoard value = new ViewDashboardBoard(board);

        BoardRoleService aspect = new BoardRoleService();
        ReflectionTestUtils.setField(aspect, "authenticationService", (AuthenticationService) () -> user("u2"));
        ReflectionTestUtils.setField(aspect, "boardDao", stub(BoardDao.class, (method, args) -> {
            if ("checkBoardRole".equals(method.getName())) {
                return 1L;
            }
            return null;
        }));
        ReflectionTestUtils.setField(aspect, "widgetDao", stub(WidgetDao.class, (method, args) -> {
            if ("checkWidgetRole".equals(method.getName())) {
                return 0L;
            }
            return null;
        }));
        ReflectionTestUtils.setField(aspect, "datasetDao", stub(DatasetDao.class, (method, args) -> null));
        ReflectionTestUtils.setField(aspect, "datasourceDao", stub(DatasourceDao.class, (method, args) -> null));

        ProceedingJoinPoint joinPoint = stub(ProceedingJoinPoint.class, (method, args) -> {
            if ("proceed".equals(method.getName())) {
                return value;
            }
            if ("getArgs".equals(method.getName())) {
                return new Object[]{1L};
            }
            return null;
        });

        ViewDashboardBoard result = (ViewDashboardBoard) aspect.getBoardData(joinPoint);
        JSONArray rows = ((JSONObject) result.getLayout()).getJSONArray("rows");
        JSONObject widget = rows.getJSONObject(0).getJSONArray("widgets").getJSONObject(0);
        JSONObject serializedWidget = widget.getJSONObject("widget");

        Assert.assertEquals(Boolean.FALSE, widget.getBoolean("hasRole"));
        Assert.assertFalse("widget data must be redacted when the caller has no widget grant",
                serializedWidget.containsKey("data"));
    }

    @Test
    public void widgetWithoutReadGrantIsNotReturned() {
        DashboardWidget widget = widget(5L, "{\"datasetId\":1}");
        boolean[] fetched = {false};
        WidgetDao widgetDao = stub(WidgetDao.class, (method, args) -> {
            if ("checkWidgetRole".equals(method.getName())) {
                return 0L;
            }
            if ("getWidget".equals(method.getName())) {
                fetched[0] = true;
                return widget;
            }
            return null;
        });

        WidgetService service = widgetService(widgetDao);
        ViewDashboardWidget result = service.getWidget("u2", 5L);

        Assert.assertNull(result);
        Assert.assertFalse("getWidget must not be called after a read denial", fetched[0]);
    }

    @Test
    public void widgetWithReadGrantIsReturned() {
        DashboardWidget widget = widget(5L, "{\"datasetId\":1}");
        boolean[] fetched = {false};
        WidgetDao widgetDao = stub(WidgetDao.class, (method, args) -> {
            if ("checkWidgetRole".equals(method.getName())) {
                return 1L;
            }
            if ("getWidget".equals(method.getName())) {
                fetched[0] = true;
                return widget;
            }
            return null;
        });

        WidgetService service = widgetService(widgetDao);
        ViewDashboardWidget result = service.getWidget("u2", 5L);

        Assert.assertNotNull(result);
        Assert.assertTrue(fetched[0]);
    }

    @Test
    public void datasetDeleteIsBlockedWhenAWidgetStillUsesIt() {
        boolean[] deleted = {false};
        DatasetDao datasetDao = stub(DatasetDao.class, (method, args) -> {
            if ("delete".equals(method.getName())) {
                deleted[0] = true;
                return 1;
            }
            return null;
        });
        WidgetDao widgetDao = stub(WidgetDao.class, (method, args) -> {
            if ("getWidgetDependencyList".equals(method.getName())) {
                return Collections.singletonList(widget(1L, "{\"datasetId\":5}"));
            }
            return null;
        });

        DatasetService service = new DatasetService();
        ReflectionTestUtils.setField(service, "datasetDao", datasetDao);
        ReflectionTestUtils.setField(service, "widgetDao", widgetDao);

        ServiceStatus status = service.delete("u2", 5L);

        Assert.assertEquals("2", status.getStatus());
        Assert.assertFalse(deleted[0]);
    }

    @Test
    public void datasourceDeleteIsBlockedWhenADatasetStillUsesIt() {
        boolean[] deleted = {false};
        DatasourceDao datasourceDao = stub(DatasourceDao.class, (method, args) -> {
            if ("delete".equals(method.getName())) {
                deleted[0] = true;
                return 1;
            }
            return null;
        });
        DatasetDao datasetDao = stub(DatasetDao.class, (method, args) -> {
            if ("getDatasetDependencyList".equals(method.getName())) {
                DashboardDataset dataset = new DashboardDataset();
                dataset.setId(1L);
                dataset.setName("ds");
                dataset.setData("{\"datasource\":9}");
                return Collections.singletonList(dataset);
            }
            return null;
        });
        WidgetDao widgetDao = stub(WidgetDao.class, (method, args) -> {
            if ("getWidgetDependencyList".equals(method.getName())) {
                return Collections.emptyList();
            }
            return null;
        });

        DatasourceService service = new DatasourceService();
        ReflectionTestUtils.setField(service, "datasourceDao", datasourceDao);
        ReflectionTestUtils.setField(service, "datasetDao", datasetDao);
        ReflectionTestUtils.setField(service, "widgetDao", widgetDao);

        ServiceStatus status = service.delete("u2", 9L);

        Assert.assertEquals("2", status.getStatus());
        Assert.assertFalse(deleted[0]);
    }

    private static ConfigRuleService aspect(String userId, List<Long> menuIds, DashboardRole role) {
        PermissionService permissionService = new PermissionService();
        ReflectionTestUtils.setField(permissionService, "adminUserId", ADMIN);
        ReflectionTestUtils.setField(permissionService, "menuDao", stub(MenuDao.class, (method, args) -> {
            if ("getMenuIdByUserRole".equals(method.getName())) {
                return menuIds;
            }
            return null;
        }));

        ConfigRuleService aspect = new ConfigRuleService();
        ReflectionTestUtils.setField(aspect, "authenticationService", (AuthenticationService) () -> user(userId));
        ReflectionTestUtils.setField(aspect, "permissionService", permissionService);
        ReflectionTestUtils.setField(aspect, "roleDao", stub(RoleDao.class, (method, args) -> {
            if ("getRole".equals(method.getName())) {
                return role;
            }
            if ("getRoleList".equals(method.getName())) {
                return Collections.emptyList();
            }
            return null;
        }));
        return aspect;
    }

    private static WidgetService widgetService(WidgetDao widgetDao) {
        PermissionService permissionService = new PermissionService();
        ReflectionTestUtils.setField(permissionService, "adminUserId", ADMIN);
        ReflectionTestUtils.setField(permissionService, "widgetDao", widgetDao);

        WidgetService service = new WidgetService();
        ReflectionTestUtils.setField(service, "permissionService", permissionService);
        ReflectionTestUtils.setField(service, "widgetDao", widgetDao);
        return service;
    }

    private static PermissionService permissionService(List<Long> menuIds) {
        PermissionService permissionService = new PermissionService();
        ReflectionTestUtils.setField(permissionService, "adminUserId", ADMIN);
        ReflectionTestUtils.setField(permissionService, "menuDao", stub(MenuDao.class, (method, args) -> {
            if ("getMenuIdByUserRole".equals(method.getName())) {
                return menuIds;
            }
            return null;
        }));
        return permissionService;
    }

    private static AdminSerivce adminService(UserDao userDao, PermissionService permissionService) {
        AdminSerivce service = new AdminSerivce();
        ReflectionTestUtils.setField(service, "adminUid", ADMIN);
        ReflectionTestUtils.setField(service, "userDao", userDao);
        ReflectionTestUtils.setField(service, "permissionService", permissionService);
        return service;
    }

    private static AdminSerivce proxy(RecordingAdminService target, ConfigRuleService aspect) {
        AspectJProxyFactory factory = new AspectJProxyFactory(target);
        factory.addAspect(aspect);
        return factory.getProxy();
    }

    private static DashboardRole role(String roleId, String ownerId) {
        DashboardRole role = new DashboardRole();
        role.setRoleId(roleId);
        role.setUserId(ownerId);
        return role;
    }

    private static List<Long> menus(Long... values) {
        List<Long> list = new ArrayList<>();
        Collections.addAll(list, values);
        return list;
    }

    private static User user(String userId) {
        User user = new User(userId, "", Collections.emptyList());
        user.setUserId(userId);
        return user;
    }

    private static DashboardWidget widget(Long id, String data) {
        DashboardWidget widget = new DashboardWidget();
        widget.setId(id);
        widget.setName("widget-" + id);
        widget.setCategoryName("cat");
        widget.setData(data);
        widget.setCreateTime(new Timestamp(0));
        widget.setUpdateTime(new Timestamp(0));
        return widget;
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, Stub stub) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class[]{type}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                if ("toString".equals(method.getName())) {
                    return type.getSimpleName();
                }
                if ("hashCode".equals(method.getName())) {
                    return System.identityHashCode(proxy);
                }
                if ("equals".equals(method.getName())) {
                    return proxy == args[0];
                }
            }
            Object result = stub.invoke(method, args);
            if (result == null && method.getReturnType().isPrimitive()) {
                return primitiveDefault(method.getReturnType());
            }
            return result;
        });
    }

    private static Object primitiveDefault(Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == double.class) {
            return 0D;
        }
        if (type == float.class) {
            return 0F;
        }
        if (type == short.class) {
            return (short) 0;
        }
        if (type == byte.class) {
            return (byte) 0;
        }
        return '\0';
    }

    private interface Stub {
        Object invoke(Method method, Object[] args);
    }

    private static class RecordingAdminService extends AdminSerivce {
        boolean deleteUserCalled;
        boolean deleteRoleCalled;

        @Override
        public ServiceStatus deleteUser(String userId) {
            deleteUserCalled = true;
            return new ServiceStatus(ServiceStatus.Status.Success, "success");
        }

        @Override
        public ServiceStatus deleteRole(String roleId) {
            deleteRoleCalled = true;
            return new ServiceStatus(ServiceStatus.Status.Success, "success");
        }
    }
}
