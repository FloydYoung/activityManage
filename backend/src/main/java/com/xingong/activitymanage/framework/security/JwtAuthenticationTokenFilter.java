package com.xingong.activitymanage.framework.security;

import com.xingong.activitymanage.common.constant.Constants;
import com.xingong.activitymanage.common.security.JwtUtils;
import com.xingong.activitymanage.common.security.LoginUser;
import com.xingong.activitymanage.framework.redis.RedisCache;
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

    private final JwtUtils jwtUtils;
    private final RedisCache redisCache;

    public JwtAuthenticationTokenFilter(JwtUtils jwtUtils, RedisCache redisCache) {
        this.jwtUtils = jwtUtils;
        this.redisCache = redisCache;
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
                if (loginUser != null) {
                    List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                    if (loginUser.getRoles() != null) {
                        loginUser.getRoles().forEach(role ->
                                authorities.add(new SimpleGrantedAuthority(Constants.ROLE_PREFIX + role)));
                    }
                    if (loginUser.getPermissions() != null) {
                        loginUser.getPermissions().forEach(perm ->
                                authorities.add(new SimpleGrantedAuthority(perm)));
                    }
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
}
