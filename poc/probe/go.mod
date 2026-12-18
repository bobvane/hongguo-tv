module hongguo-tv/poc/probe

go 1.22

require github.com/beilunyang/openhongguo v0.0.0

// 指向本地的 openhongguo 源码（v0.4.1 + PR #30 补丁）；按需改成你的路径。
replace github.com/beilunyang/openhongguo => /vol1/hermes/cache/scratch/oss/openhongguo
