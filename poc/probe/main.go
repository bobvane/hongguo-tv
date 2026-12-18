// poc/probe — 验证「匿名设备注册 → 搜索 → 分集 → 播放模型 → 内容密钥 → 视频取流」
//
// 依赖：github.com/beilunyang/openhongguo（v0.4.1 + PR #30 补丁）与 Go ≥1.22。
// 运行（外网走代理时）：
//
//	HTTPS_PROXY=http://192.168.2.5:7893 go run ./poc/probe
//
// 设备档案写到 PROFILE（默认 ./anonymous.json）。
package main

import (
	"context"
	"fmt"
	"io"
	"log"
	"net/http"
	"os"
	"time"

	"github.com/beilunyang/openhongguo/adapters"
	"github.com/beilunyang/openhongguo/sdk"
)

func getenv(k, def string) string {
	if v := os.Getenv(k); v != "" {
		return v
	}
	return def
}

func main() {
	profile := getenv("PROFILE", "anonymous.json")
	query := getenv("QUERY", "重生")
	ctx, cancel := context.WithTimeout(context.Background(), 120*time.Second)
	defer cancel()

	client, err := adapters.NewClient(profile, sdk.Options{Logger: log.New(io.Discard, "", 0)})
	if err != nil {
		log.Fatal(err)
	}
	page, err := client.Search(ctx, query, sdk.SearchOptions{})
	if err != nil || len(page.Items) == 0 {
		log.Fatalf("search failed: %v", err)
	}
	fmt.Printf("search %q → %d 条；首条：%s (%s)\n", query, len(page.Items), page.Items[0].Title, page.Items[0].ID)

	eps, err := client.ListEpisodes(ctx, page.Items[0].ID, sdk.EpisodeOptions{})
	if err != nil || len(eps.Items) == 0 {
		log.Fatalf("episodes failed: %v", err)
	}
	fmt.Printf("episodes → %d 集\n", len(eps.Items))

	pb, err := client.ResolvePlayback(ctx, eps.Items[0].ID, sdk.PlaybackOptions{})
	if pb == nil {
		log.Fatalf("playback failed: %v", err)
	}
	fmt.Printf("playback ok: protected=%v streams=%d expiresAt=%d\n", pb.Protected, len(pb.Streams), pb.ExpiresAt)
	for _, s := range pb.Streams {
		fmt.Printf("  %-5s %-8s %4dx%-4d %d kbps\n", s.Definition, s.Codec, s.Width, s.Height, s.Bitrate/1000)
	}
	if pb.Protected {
		if k, kerr := sdk.ContentKey(pb); kerr != nil {
			fmt.Println("ContentKey err:", kerr)
		} else {
			fmt.Printf("ContentKey ok: %s\n", k.Hex)
		}
	}
	last := pb.Streams[len(pb.Streams)-1]
	req, _ := http.NewRequest("GET", last.URL, nil)
	req.Header.Set("Range", "bytes=0-1023")
	req.Header.Set("User-Agent", "Mozilla/5.0")
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		fmt.Println("stream probe err:", err)
		return
	}
	defer resp.Body.Close()
	b, _ := io.ReadAll(io.LimitReader(resp.Body, 16))
	fmt.Printf("stream probe: HTTP %d content-range=%s first16=%x\n", resp.StatusCode, resp.Header.Get("Content-Range"), b)
}
