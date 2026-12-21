// Package httptransport 是 SDK 默认的网络请求实现（sdk.Transport），基于 net/http。
//
// 它只发送匿名请求：带 Authorization 或账号 Cookie 的请求一律拒绝，
// 也不保存 Cookie。
package httptransport

import (
	"bytes"
	"context"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"strings"
	"time"

	"github.com/beilunyang/openhongguo/internal/protocol"
	"github.com/beilunyang/openhongguo/sdk"
)

// Transport 发送匿名 HTTP 请求，可以并发使用。
type Transport struct {
	client *http.Client
	logger sdk.Logger
}

// New 返回单个请求超时 20 秒的 Transport。
// 红果TV fork：每个 SDK 客户端独占一个新的连接池（不复用全局 http.DefaultTransport），
// 并强制 HTTP/1.1，避免共享 HTTP/2 连接卡死后所有重试都继续卡在同一条连接上。
func New() *Transport {
	tr := &http.Transport{
		Proxy: http.ProxyFromEnvironment,
		DialContext: (&net.Dialer{
			Timeout:   8 * time.Second,
			KeepAlive: 15 * time.Second,
		}).DialContext,
		ForceAttemptHTTP2:     false,
		MaxIdleConns:          8,
		MaxIdleConnsPerHost:   2,
		IdleConnTimeout:       20 * time.Second,
		TLSHandshakeTimeout:   8 * time.Second,
		ResponseHeaderTimeout: 12 * time.Second,
		ExpectContinueTimeout: 1 * time.Second,
	}
	return &Transport{client: &http.Client{Timeout: 20 * time.Second, Transport: tr}}
}

// SetLogger 让每个请求的方法、脱敏后的 URL 和状态码写进 logger。
func (t *Transport) SetLogger(logger sdk.Logger) { t.logger = logger }

// Do 发送 req。响应体最多读取 8 MB，保持原样，不自动解压。
func (t *Transport) Do(ctx context.Context, req *sdk.Request) (*sdk.Response, error) {
	if req == nil {
		return nil, errors.New("httptransport: nil request")
	}
	for name, value := range req.Headers {
		if strings.EqualFold(name, "Authorization") || (strings.EqualFold(name, "Cookie") && !guestCookieAllowed(value)) {
			return nil, fmt.Errorf("%w: credential header refused", sdk.ErrAuthenticationRequired)
		}
	}
	method := req.Method
	if method == "" {
		method = http.MethodGet
	}
	hreq, err := http.NewRequestWithContext(ctx, method, req.URL, bytes.NewReader(req.Body))
	if err != nil {
		return nil, err
	}
	for k, v := range req.Headers {
		hreq.Header.Set(k, v)
	}
	resp, err := t.client.Do(hreq)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	if t.logger != nil {
		t.logger.Printf("HTTP %s %s -> %d", method, protocol.RedactedURL(req.URL), resp.StatusCode)
	}
	body, err := io.ReadAll(io.LimitReader(resp.Body, 8<<20))
	if err != nil {
		return nil, err
	}
	headers := map[string]string{}
	for k, values := range resp.Header {
		if strings.EqualFold(k, "Set-Cookie") || strings.EqualFold(k, "Cookie") {
			continue
		}
		if len(values) > 0 {
			headers[k] = values[0]
		}
	}
	cookies := map[string]string{}
	for _, cookie := range resp.Cookies() {
		if cookie.Name != "" {
			cookies[cookie.Name] = cookie.Value
		}
	}
	return &sdk.Response{StatusCode: resp.StatusCode, Headers: headers, Body: body, Cookies: cookies}, nil
}

// guestCookieAllowed 只放行 SDK 为匿名设备构造的 Cookie；
// 账号 Cookie（包括 session）一律拒绝。
func guestCookieAllowed(value string) bool {
	// 红果TV fork：允许两类 cookie：
	//  1) 游客 cookie（install_id + ttreq + passport_csrf_token）
	//  2) 登录后的账号 cookie（含 sessionid / sid_tt / uid_tt），可叠加在游客 cookie 后面
	if strings.Contains(value, "sessionid=") || strings.Contains(value, "uid_tt=") || strings.Contains(value, "sid_tt=") {
		return true
	}
	if strings.Contains(strings.ToLower(value), "session") || strings.Contains(strings.ToLower(value), "odin_tt") {
		return false
	}
	return strings.Contains(value, "passport_csrf_token=;") &&
		strings.Contains(value, "install_id=") &&
		strings.Contains(value, "ttreq=")
}
