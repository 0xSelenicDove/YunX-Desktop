package com.yunx.app.data.network.video

/**
 * 从抖音作品页的界面组件里读取作品详情（只读，不改动页面）。
 *
 * 页面是 React 应用，作品详情就在组件的 props 里。按**作品 id** 精确匹配：
 * 页面上还有推荐作品，被带到信息流时更是如此，认错就会下载到别人的作品。
 */
internal object DouyinPageState {

    private val WORK_ID = Regex("""\d+""")

    fun isWorkId(text: String): Boolean = WORK_ID.matches(text)

    fun readyCheckJs(workId: String): String = script(workId, "return String(!!findWork());")

    /** 返回结构与 `DouyinParser` 的取数脚本一致 */
    fun extractJs(workId: String): String = script(
        workId,
        """
        var work = findWork();
        if (!work) return { error: 'work-not-found' };
        function firstUrl(list) {
          if (!list) return '';
          var item = Array.isArray(list) ? list[0] : list;
          if (typeof item === 'string') return item;
          return (item && (item.src || (item.urlList && item.urlList[0]))) || '';
        }
        var images = [], motions = [];
        (work.images || []).forEach(function (image) {
          var url = firstUrl(image.urlList);
          if (!url) return;
          images.push(url);
          motions.push(firstUrl(image.video && image.video.playAddr));
        });
        var video = work.video || {};
        return {
          title: work.desc || '',
          author: (work.authorInfo || work.author || {}).nickname || '',
          // 图文作品的 playAddr 是背景音乐，不是视频
          video: images.length ? '' : (firstUrl(video.playAddr) || firstUrl(video.playApi)),
          images: images,
          motions: motions,
          src: 'page-state',
          motionCount: motions.filter(Boolean).length,
          cover: firstUrl(video.coverUrlList) || firstUrl(video.cover)
        };
        """
    )

    private fun script(workId: String, body: String): String {
        require(isWorkId(workId)) { "非法的抖音作品 id: $workId" }
        return """
(function () {
  var workId = '$workId';
  var ANCHORS = '[data-e2e="video-detail"],[data-e2e="note-detail"],[data-e2e="player-container"],' +
    '[data-e2e="detail-video-info"],video,h1';
  var MAX_ANCESTORS = 80, MAX_DEPTH = 3, MAX_KEYS = 200;
  function isWork(value) {
    return String(value.awemeId || value.aweme_id || '') === workId && !!(value.video || value.images);
  }
  function search(value, depth, seen) {
    if (!value || typeof value !== 'object' || value.nodeType || value.${'$'}${'$'}typeof || seen.has(value)) return null;
    seen.add(value);
    if (isWork(value)) return value;
    var keys = depth > 0 ? Object.keys(value) : [];
    if (keys.length > MAX_KEYS) return null;
    for (var i = 0; i < keys.length; i++) {
      var found = null;
      try { found = search(value[keys[i]], depth - 1, seen); } catch (e) {}
      if (found) return found;
    }
    return null;
  }
  function findWork() {
    var seen = new Set(), visited = new Set();
    var nodes = document.querySelectorAll(ANCHORS);
    for (var n = 0; n < nodes.length; n++) {
      var key = Object.keys(nodes[n]).find(function (k) { return k.indexOf('__reactFiber${'$'}') === 0; });
      var fiber = key && nodes[n][key];
      for (var up = 0; fiber && up < MAX_ANCESTORS && !visited.has(fiber); up++, fiber = fiber.return) {
        visited.add(fiber);
        var found = search(fiber.memoizedProps, MAX_DEPTH, seen);
        if (found) return found;
      }
    }
    return null;
  }
  $body
})()
"""
    }
}
