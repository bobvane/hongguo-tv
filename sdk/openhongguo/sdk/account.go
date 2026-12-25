package sdk

import (
	"context"
	"encoding/json"
	"fmt"
	"net/http"
	"net/url"
	"strconv"
	"sync"

	"github.com/beilunyang/openhongguo/internal/protocol"
	"github.com/beilunyang/openhongguo/internal/protocol/sign"
)

// simpleJar 是最小的 http.CookieJar：按名字存 cookie，忽略域名/路径。
type simpleJar struct {
	mu    sync.Mutex
	store map[string]*http.Cookie
}

func newSimpleJar() *simpleJar { return &simpleJar{store: map[string]*http.Cookie{}} }

func (j *simpleJar) SetCookies(_ *url.URL, cookies []*http.Cookie) {
	j.mu.Lock()
	defer j.mu.Unlock()
	for _, c := range cookies {
		cc := *c
		j.store[c.Name] = &cc
	}
}

func (j *simpleJar) Cookies(_ *url.URL) []*http.Cookie { return j.cookies(nil) }

func (j *simpleJar) cookies(_ *url.URL) []*http.Cookie {
	j.mu.Lock()
	defer j.mu.Unlock()
	out := make([]*http.Cookie, 0, len(j.store))
	for _, c := range j.store {
		out = append(out, c)
	}
	return out
}

// signedAccountGet 发一个带匿名设备签名 + 账号 cookie 的 GET 请求。
func (c *Client) signedAccountGet(ctx context.Context, path string, extras [][2]string) ([]byte, error) {
	return withFreshDevice(ctx, c, false, func(ctx context.Context) ([]byte, error) {
		p, err := c.ensureGuest(ctx)
		if err != nil {
			return nil, err
		}
		pairs := append(protocol.DeviceQueryPairs(c.identity(p)), extras...)
		ticket := c.clock().UnixMilli()
		rawQuery, headers := sign.SignGETPath(path, pairs, ticket, p.DeviceID, protocol.VersionName, nil)
		raw, _, err := c.doRaw(ctx, "GET", c.apiOrigin+path+"?"+rawQuery, anonymousHeaders(c, p, ticket, headers), nil)
		return raw, err
	})
}

// UserInfo 返回当前登录账号的资料（/reading/user/info/v1/）。
func (c *Client) UserInfo(ctx context.Context) (map[string]any, error) {
	raw, err := c.signedAccountGet(ctx, "/reading/user/info/v1/", nil)
	if err != nil {
		return nil, err
	}
	var parsed struct {
		Code int            `json:"code"`
		Msg  string         `json:"message"`
		Data map[string]any `json:"data"`
	}
	if err := json.Unmarshal(raw, &parsed); err != nil {
		return nil, err
	}
	if parsed.Code != 0 {
		return nil, fmt.Errorf("biz error code=%d msg=%s", parsed.Code, parsed.Msg)
	}
	return parsed.Data, nil
}

// FavoriteSeries 返回云端收藏的剧（bookshelf/video/list → GetSeriesBatch）。
func (c *Client) FavoriteSeries(ctx context.Context) ([]map[string]any, error) {
	raw, err := c.signedAccountGet(ctx, "/reading/bookapi/bookshelf/video/list/v1/", [][2]string{{"count", "100"}, {"offset", "0"}})
	if err != nil {
		return nil, err
	}
	var parsed struct {
		Code int    `json:"code"`
		Msg  string `json:"message"`
		Data struct {
			List []struct {
				SeriesID string `json:"series_id"`
			} `json:"video_shelf_info"`
		} `json:"data"`
	}
	if err := json.Unmarshal(raw, &parsed); err != nil {
		return nil, err
	}
	if parsed.Code != 0 {
		return nil, fmt.Errorf("biz error code=%d msg=%s", parsed.Code, parsed.Msg)
	}
	ids := make([]string, 0, len(parsed.Data.List))
	for _, it := range parsed.Data.List {
		if it.SeriesID != "" {
			ids = append(ids, it.SeriesID)
		}
	}
	out := make([]map[string]any, 0, len(ids))
	if len(ids) == 0 {
		return out, nil
	}
	details, err := c.GetSeriesBatch(ctx, ids)
	if err != nil {
		// 有 id 但取不到详情时，至少把 id 返回给上层
		for _, id := range ids {
			out = append(out, map[string]any{"id": id, "title": id})
		}
		return out, nil
	}
	for _, d := range details {
		if d.Series == nil {
			continue
		}
		s := d.Series
		out = append(out, map[string]any{
			"id": s.ID, "title": s.Title, "cover_url": s.CoverURL,
			"episode_count": s.EpisodeCount, "category": s.Category,
			"description": s.Description, "season_index": s.SeasonIndex,
			"is_multi_season": s.IsMultiSeason, "author": s.Author,
		})
	}
	return out, nil
}

// SubscribeList 返回追更/预约列表。
func (c *Client) SubscribeList(ctx context.Context) ([]map[string]any, error) {
	raw, err := c.signedAccountGet(ctx, "/reading/user/subscribe/list/v1/", nil)
	if err != nil {
		return nil, err
	}
	var parsed struct {
		Code int    `json:"code"`
		Msg  string `json:"message"`
		Data struct {
			Items []map[string]any `json:"subscribe_items"`
		} `json:"data"`
	}
	if err := json.Unmarshal(raw, &parsed); err != nil {
		return nil, err
	}
	if parsed.Code != 0 {
		return nil, fmt.Errorf("biz error code=%d msg=%s", parsed.Code, parsed.Msg)
	}
	out := make([]map[string]any, 0, len(parsed.Data.Items))
	for _, it := range parsed.Data.Items {
		out = append(out, map[string]any{
			"itemId":   str(it["item_id"]),
			"name":     str(it["name"]),
			"desc":     str(it["item_desc"]),
			"online":   it["is_online"] == true,
			"cover":    str(it["cover"]),
		})
	}
	return out, nil
}

// MsgCount 返回未读消息数。
func (c *Client) MsgCount(ctx context.Context) (int, error) {
	raw, err := c.signedAccountGet(ctx, "/reading/msgapi/getnewmsggroupcount/v1/", nil)
	if err != nil {
		return 0, err
	}
	var parsed struct {
		Code int `json:"code"`
		Data struct {
			Total json.Number `json:"total"`
		} `json:"data"`
	}
	if err := json.Unmarshal(raw, &parsed); err != nil {
		return 0, err
	}
	if parsed.Code != 0 {
		return 0, fmt.Errorf("biz error code=%d", parsed.Code)
	}
	n, _ := strconv.Atoi(parsed.Data.Total.String())
	return n, nil
}

func str(v any) string {
	if v == nil {
		return ""
	}
	if s, ok := v.(string); ok {
		return s
	}
	return ""
}
