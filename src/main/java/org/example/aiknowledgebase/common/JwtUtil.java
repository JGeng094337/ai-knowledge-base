package org.example.aiknowledgebase.common;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;

@Component
public class JwtUtil {      //负责token的生成，解析和验证
    @Value("${jwt.secret}")     //BASE64密钥
    private String secret;

    @Value("${jwt.expiration}")     //Token有效期
    private long expiration;

    private SecretKey getKey(){     //获取签名密钥
        byte[] keyBytes = Decoders.BASE64.decode(secret);       //解码BASE64编码的secret，用字节数组装起来
        return Keys.hmacShaKeyFor(keyBytes);        //返回使用keys.hmacShaKeyFor()生成安全的签名密钥
    }

    public String generateToken(Long userId,String userName){        //生成Token
        return Jwts.builder()
                .subject(userId.toString())     //subject:存储userId
                .claim("userName",userName)     //新建自定义声明用户名存储
                .issuedAt(new Date())       //签发时间（当前时间）
                .expiration(new Date(System.currentTimeMillis() + expiration))      //有效期限（当前时间加上有效期）
                .signWith(getKey())     //使用密钥签名
                .compact();
    }

    public Claims parseToken(String token){     //解析Token
        //使用相同的签名密钥解析Token，返回Claims包含所有声明信息，如果Token无效或过期会抛异常
        return Jwts.parser()
                .verifyWith(getKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public Long getUserId(String token){     //提取用户ID
        return Long.parseLong(parseToken(token).getSubject());        //解析Token后获取subject字段并且转为Integer类型
    }

    @PostConstruct
    void validateConfiguration() {
        try {
            if (Decoders.BASE64.decode(secret).length < 32) {
                throw new IllegalStateException("JWT_SECRET解码后必须至少为32字节");
            }
        } catch (RuntimeException e) {
            throw new IllegalStateException("JWT_SECRET必须是合法Base64且解码后至少为32字节", e);
        }
        if (expiration <= 0) {
            throw new IllegalStateException("JWT_EXPIRATION_MS必须大于0");
        }
    }

    public Long getUserId(Claims claims) {
        return Long.parseLong(claims.getSubject());
    }

    public String getUserName(String token){        //获取用户名
        return parseToken(token).get("userName",String.class);      //解析Token后获取userName自定义声明
    }
}
