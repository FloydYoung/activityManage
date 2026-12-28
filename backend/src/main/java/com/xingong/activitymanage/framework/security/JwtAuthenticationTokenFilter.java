package com.xingong.activitymanage.framework.security;

import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.security.JwtUtils;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.framework.redis.RedisCache;
import com.xingong.activitymanage.system.mapper.SysUserMapper;
import com.xingong.activitymanage.system.service.OrganizationPermissionService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * JWT 认证过滤器：解析 token 并从 Redis 恢复登录态
 */
@Component
public class JwtAuthenticationTokenFilter extends OncePerRequestFilter {

    @org.springframework.beans.factory.annotation.Autowired
    private com.xingong.activitymanage.system.mapper.SysRoleMapper roleMapper;
    private final JwtUtils jwtUtils;
    private final RedisCache redisCache;
    private final SysUserMapper sysUserMapper;
    private final OrganizationPermissionService organizationPermissions;

    public JwtAuthenticationTokenFilter(JwtUtils jwtUtils, RedisCache redisCache,
                                        SysUserMapper sysUserMapper, OrganizationPermissionService organizationPermissions) {
        this.organizationPermissions = organizationPermissions;
        this.jwtUtils = jwtUtils;
        this.redisCache = redisCache;
        this.sysUserMapper = sysUserMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String token = getToken(request);
        if (token != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                Claims claims = jwtUtils.parseToken(token);
                String userId = claims.getSubject();
                String uuid = claims.getId();
                LoginUser loginUser = redisCache.getObject(Constants.LOGIN_TOKEN_KEY + userId + ":" + uuid, LoginUser.class);
                if (loginUser != null && userId.equals(String.valueOf(loginUser.getUserId()))) {
                    // 首次登录/管理员重置后，只允许改密、查询本人信息、退出登录。
                    // 必须读数据库，Redis 缓存丢失不能绕过强制改密。
                    Integer required = sysUserMapper.selectMustChangePassword(loginUser.getUserId());
                    if (required != null && required == 1
                            && !isPasswordChangeAllowed(request.getRequestURI())) {
                        response.setStatus(HttpServletResponse.SC_OK);
                        response.setContentType("application/json;charset=UTF-8");
                        response.getWriter().write(
                                "{\"code\":403,\"message\":\"请先修改初始密码\",\"data\":null}");
                        return;
                    }
                    // 旧会话只保留仍在数据库中的角色，新增权限由重新登录获取。
                    var live = roleMapper.selectRolesByUserId(loginUser.getUserId()).stream()
                            .map(r -> r.getRoleCode()).toList();
                    loginUser.setRoles(loginUser.getRoles().stream().filter(live::contains).toList());
                    var resolved = organizationPermissions.resolve(loginUser);
                    loginUser.setCurrentOrganizationId(resolved.currentOrganizationId());
                    if (loginUser.miniSession) com.xingong.activitymanage.common.security.WorkspacePolicy.applyMini(loginUser, resolved);
                    else com.xingong.activitymanage.common.security.WorkspacePolicy.apply(loginUser, resolved, loginUser.workspace, false);
                    var context = loginUser.getOrganizationContext();
                    List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                    if (loginUser.effectiveRoles() != null) {
                        loginUser.effectiveRoles().forEach(role ->
                                authorities.add(new SimpleGrantedAuthority(Constants.ROLE_PREFIX + role)));
                    }
                    if (loginUser.getPermissions() != null) {
                        loginUser.getPermissions().forEach(perm ->
                                authorities.add(new SimpleGrantedAuthority(perm)));
                    }

                    // 独立命名空间，不生成 ROLE_ADMIN 等全局权限。
                    context.currentRoles().forEach(role -> authorities.add(new SimpleGrantedAuthority(
                            "ORG:" + context.currentOrganizationId() + ":" + role)));
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(loginUser, null, authorities);
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (Exception ignored) {
                // token 非法/过期或 Redis 中不存在：不设置认证，交由 AuthenticationEntryPoint 返回 401
            }
        }
        filterChain.doFilter(request, response);
    }

    private String getToken(HttpServletRequest request) {
        String header = request.getHeader(Constants.TOKEN_HEADER);
        if (header != null && header.startsWith(Constants.TOKEN_PREFIX)) {
            return header.substring(Constants.TOKEN_PREFIX.length());
        }
        return null;
    }

    /** 强制改密期间仍允许的认证接口 */
    private boolean isPasswordChangeAllowed(String uri) {
        return uri != null && (uri.endsWith("/api/auth/password")
                || uri.endsWith("/api/auth/logout")
                || uri.endsWith("/api/auth/info"));
    }
}
