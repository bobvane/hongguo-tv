package sdk

import (
	"bytes"
	"context"
	"encoding/base64"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strconv"
	"strings"
	"time"
)

// 抖音扫码登录（红果网页应用）。参数与桌面客户端一致，均为实测可用值。
const (
	dyClientKey    = "awq615vmv7onbdx9"
	dyOrigin       = "https://open.douyin.com"
	dyRedirectBase = "https://hongguoduanju.com"
	hgOrigin       = "https://hongguoduanju.com"
	dyUA           = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
)

func dyHTTPClient() *http.Client { return &http.Client{Timeout: 25 * time.Second} }

// DyQR 是一次抖音扫码登录的二维码信息。
type DyQR struct {
	Token    string `json:"token"`
	State    string `json:"state"`
	PngBase64 string `json:"pngBase64"`
	IndexURL string `json:"indexUrl,omitempty"`
}

// DyQrStart 取抖音扫码登录二维码。
func DyQrStart(ctx context.Context) (*DyQR, error) {
	state := "hg" + strconv.FormatInt(time.Now().Unix(), 10)
	redirect := dyRedirectBase + "#next=%2F"
	q := url.Values{}
	q.Set("client_key", dyClientKey)
	q.Set("response_type", "code")
	q.Set("scope", "user_info")
	q.Set("state", state)
	q.Set("redirect_uri", redirect)
	q.Set("next", redirect)
	q.Set("jump_type", "native")
	q.Set("need_logo", "true")
	q.Set("need_short_url", "true")
	q.Set("customize_params", `{"comment_id":"","source":"pc_auth","not_skip_confirm":"true","enter_from":""}`)
	q.Set("account_sdk_source", "web")
	q.Set("aid", "513755")
	q.Set("language", "zh")
	q.Set("passport_jssdk_version", "3.4.10")
	q.Set("passport_jssdk_type", "normal")
	req, err := http.NewRequestWithContext(ctx, "GET", dyOrigin+"/oauth/get_qrcode/?"+q.Encode(), nil)
	if err != nil {
		return nil, err
	}
	req.Header.Set("User-Agent", dyUA)
	req.Header.Set("Referer", hgOrigin+"/")
	resp, err := dyHTTPClient().Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	body, _ := io.ReadAll(io.LimitReader(resp.Body, 1<<20))
	var parsed struct {
		Message string `json:"message"`
		Data    struct {
			ErrorCode   int    `json:"error_code"`
			Description string `json:"description"`
			Qrcode      string `json:"qrcode"`
			Token       string `json:"token"`
			IndexURL    string `json:"qrcode_index_url"`
		} `json:"data"`
	}
	if err := json.Unmarshal(body, &parsed); err != nil {
		return nil, fmt.Errorf("douyin qr: %v", err)
	}
	if parsed.Message != "success" || parsed.Data.Token == "" || parsed.Data.Qrcode == "" {
		return nil, fmt.Errorf("douyin qr: %s (%d %s)", parsed.Message, parsed.Data.ErrorCode, parsed.Data.Description)
	}
	raw := parsed.Data.Qrcode
	if i := strings.Index(raw, "base64,"); i >= 0 {
		raw = raw[i+7:]
	}
	if _, err := base64.StdEncoding.DecodeString(raw); err != nil {
		return nil, fmt.Errorf("douyin qr: bad png: %v", err)
	}
	return &DyQR{Token: parsed.Data.Token, State: state, PngBase64: raw, IndexURL: parsed.Data.IndexURL}, nil
}

// DyPoll 是一次轮询结果。
type DyPoll struct {
	Status      string `json:"status"`
	Code        string `json:"code,omitempty"`
	RedirectURL string `json:"redirectUrl,omitempty"`
	ErrorCode   int    `json:"errorCode,omitempty"`
	Description string `json:"description,omitempty"`
}

// DyQrPoll 轮询抖音扫码状态：new / scanned / confirmed / expired。
func DyQrPoll(ctx context.Context, token, state string) (*DyPoll, error) {
	redirect := dyRedirectBase + "#next=%2F"
	q := url.Values{}
	q.Set("client_key", dyClientKey)
	q.Set("token", token)
	q.Set("scope", "user_info")
	q.Set("next", redirect)
	q.Set("state", state)
	q.Set("redirect_uri", redirect)
	q.Set("response_type", "code")
	q.Set("jump_type", "native")
	q.Set("customize_params", `{"comment_id":"","source":"pc_auth","not_skip_confirm":"true","enter_from":""}`)
	q.Set("account_sdk_source", "web")
	q.Set("aid", "513755")
	q.Set("language", "zh")
	q.Set("timestamp", strconv.FormatInt(time.Now().UnixMilli(), 10))
	req, err := http.NewRequestWithContext(ctx, "GET", dyOrigin+"/oauth/check_qrcode/?"+q.Encode(), nil)
	if err != nil {
		return nil, err
	}
	req.Header.Set("User-Agent", dyUA)
	req.Header.Set("Referer", hgOrigin+"/")
	resp, err := dyHTTPClient().Do(req)
	if err != nil {
		return nil, err
	}
	defer resp.Body.Close()
	body, _ := io.ReadAll(io.LimitReader(resp.Body, 1<<20))
	var parsed struct {
		Message string `json:"message"`
		Data    struct {
			ErrorCode   int    `json:"error_code"`
			Description string `json:"description"`
			Status      string `json:"status"`
			Code        string `json:"code"`
			RedirectURL string `json:"redirect_url"`
		} `json:"data"`
	}
	if err := json.Unmarshal(body, &parsed); err != nil {
		return nil, fmt.Errorf("douyin poll: %v", err)
	}
	out := &DyPoll{Status: parsed.Data.Status, Code: parsed.Data.Code, RedirectURL: parsed.Data.RedirectURL,
		ErrorCode: parsed.Data.ErrorCode, Description: parsed.Data.Description}
	if out.Code == "" && out.RedirectURL != "" {
		if u, err := url.Parse(out.RedirectURL); err == nil {
			out.Code = u.Query().Get("code")
		}
	}
	return out, nil
}

// DyBindResult 是抖音授权 code 换到的红果登录态。
type DyBindResult struct {
	Cookies   map[string]string `json:"cookies"`
	CookieStr string            `json:"cookieStr"`
	UserID    string            `json:"userId"`
	UserName  string            `json:"userName"`
	Avatar    string            `json:"avatar"`
	DouyinName string           `json:"douyinName,omitempty"`
	MobileMask string           `json:"mobileMask,omitempty"`
}

// DyBind 用抖音授权 code 换红果 session（复刻桌面客户端 dyBind）。
func DyBind(ctx context.Context, code, state string) (*DyBindResult, error) {
	if code == "" {
		return nil, fmt.Errorf("dyBind: empty code")
	}
	hc := dyHTTPClient()
	jar := newSimpleJar()
	hc.Jar = jar
	common := url.Values{}
	common.Set("aid", "513755")
	common.Set("passport_jssdk_version", "3.4.10")
	common.Set("passport_jssdk_type", "normal")
	common.Set("account_sdk_source", "web")
	common.Set("is_from_ttaccountsdk", "1")
	common.Set("language", "zh")
	seed := url.Values{}
	for k, v := range common {
		seed[k] = v
	}
	seed.Set("next", "/")
	req, _ := http.NewRequestWithContext(ctx, "GET", hgOrigin+"/passport/web/get_qrcode/?"+seed.Encode(), nil)
	req.Header.Set("User-Agent", dyUA)
	req.Header.Set("Referer", hgOrigin+"/")
	req.Header.Set("Origin", hgOrigin)
	r1, err := hc.Do(req)
	if err != nil {
		return nil, err
	}
	io.Copy(io.Discard, r1.Body)
	r1.Body.Close()
	u, _ := url.Parse(hgOrigin)
	csrf := ""
	for _, ck := range jar.cookies(u) {
		if ck.Name == "passport_csrf_token" {
			csrf = ck.Value
		}
	}
	body := url.Values{}
	body.Set("code", code)
	body.Set("platform", "aweme")
	body.Set("platform_app_id", "23377")
	body.Set("change_bind", "0")
	body.Set("need_mobile", "0")
	req2, _ := http.NewRequestWithContext(ctx, "POST", hgOrigin+"/passport/web/auth/bind_with_mobile_login/?"+common.Encode(),
		bytes.NewBufferString(body.Encode()))
	req2.Header.Set("User-Agent", dyUA)
	req2.Header.Set("Referer", hgOrigin+"/")
	req2.Header.Set("Origin", hgOrigin)
	req2.Header.Set("Accept", "application/json, text/javascript")
	req2.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	req2.Header.Set("X-Tt-Passport-Csrf-Token", csrf)
	r2, err := hc.Do(req2)
	if err != nil {
		return nil, err
	}
	defer r2.Body.Close()
	raw, _ := io.ReadAll(io.LimitReader(r2.Body, 1<<20))
	var parsed struct {
		Message string `json:"message"`
		Data    struct {
			ErrorCode  int    `json:"error_code"`
			Description string `json:"description"`
			UserID     json.Number `json:"user_id"`
			UserName   string `json:"name"`
			Avatar     string `json:"avatar_url"`
			Mobile     string `json:"mobile"`
			Connects   []struct {
				PlatformScreenName string `json:"platform_screen_name"`
			} `json:"connects"`
		} `json:"data"`
	}
	if err := json.Unmarshal(raw, &parsed); err != nil {
		return nil, fmt.Errorf("dyBind: %v", err)
	}
	if parsed.Message != "success" {
		return nil, fmt.Errorf("dyBind: %s (%d %s)", parsed.Message, parsed.Data.ErrorCode, parsed.Data.Description)
	}
	res := &DyBindResult{UserID: parsed.Data.UserID.String(), UserName: parsed.Data.UserName,
		Avatar: parsed.Data.Avatar, MobileMask: parsed.Data.Mobile}
	if len(parsed.Data.Connects) > 0 {
		res.DouyinName = parsed.Data.Connects[0].PlatformScreenName
	}
	res.Cookies = map[string]string{}
	parts := []string{}
	for _, ck := range jar.cookies(u) {
		res.Cookies[ck.Name] = ck.Value
		parts = append(parts, ck.Name+"="+ck.Value)
	}
	res.CookieStr = strings.Join(parts, "; ")
	if _, ok := res.Cookies["sessionid"]; !ok {
		return res, fmt.Errorf("dyBind: no sessionid in response")
	}
	return res, nil
}
