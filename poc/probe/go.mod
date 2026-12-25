module hongguo-tv/poc/probe

go 1.22

require github.com/beilunyang/openhongguo v0.0.0

// 使用主仓库内已带 fork 补丁的 SDK 源码（sdk/openhongguo）；本探针仅本地手动运行。
replace github.com/beilunyang/openhongguo => ../../sdk/openhongguo
