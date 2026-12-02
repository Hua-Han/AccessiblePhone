# -*- coding: utf-8 -*-
from docx import Document
from docx.shared import Pt, Cm, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml.ns import qn

def style_run(run, cn='宋体', en='Times New Roman', size=12, bold=False, color=None):
    run.font.name = en
    run.font.size = Pt(size)
    run.font.bold = bold
    run._element.get_or_add_rPr().get_or_add_rFonts().set(qn('w:eastAsia'), cn)
    if color is not None:
        run.font.color.rgb = RGBColor(*color)

def add_title(doc, text):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    style_run(p.add_run(text), cn='黑体', size=18, bold=True)
    p.paragraph_format.space_after = Pt(6)

def add_subtitle(doc, text):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    style_run(p.add_run(text), cn='楷体', size=12)
    p.paragraph_format.space_after = Pt(12)

def add_h1(doc, text):
    p = doc.add_paragraph()
    style_run(p.add_run(text), cn='黑体', size=16, bold=True, color=(0, 0, 0))
    p.paragraph_format.space_before = Pt(14)
    p.paragraph_format.space_after = Pt(6)

def add_h2(doc, text):
    p = doc.add_paragraph()
    style_run(p.add_run(text), cn='黑体', size=14, bold=True, color=(0, 0, 0))
    p.paragraph_format.space_before = Pt(11)
    p.paragraph_format.space_after = Pt(5)

def add_body(doc, text):
    p = doc.add_paragraph()
    style_run(p.add_run(text), cn='宋体', size=12, color=(0, 0, 0))
    p.paragraph_format.line_spacing = 1.5
    p.paragraph_format.first_line_indent = Pt(24)
    p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY

doc = Document()

# 页面设置：A4，边距 2.5cm
for sec in doc.sections:
    sec.page_width = Cm(21.0)
    sec.page_height = Cm(29.7)
    sec.top_margin = Cm(2.5)
    sec.bottom_margin = Cm(2.5)
    sec.left_margin = Cm(2.5)
    sec.right_margin = Cm(2.5)

add_title(doc, '安心桌面 软件文档')
add_subtitle(doc, '软件文档 · 原型与设计稿、演示视频')

add_h1(doc, '1 项目概述')
add_h2(doc, '1.1 项目背景')
add_body(doc, '随着我国人口老龄化程度不断加深，越来越多的老年人开始接触智能手机。但在实际使用中，老年人普遍面临“字太小看不清、功能太复杂不会用、误点广告被诱导下载、误触退出后找不到回来的入口”等困难。当前主流智能手机系统面向年轻人设计，界面信息密度大、操作门槛高，难以满足老年人的使用需求。')
add_h2(doc, '1.2 项目简介')
add_body(doc, '安心桌面（ElderShell）是一款面向老年人的 Android 应用，将手机界面改造成“看得清、按得准、退不出去”的大字桌面。它以超大字体、高对比配色和极简的卡片式布局降低操作门槛，并内置防退出锁、防广告与防误下载、语音播报、AI 对话等看护功能，让不熟悉智能手机的老人也能安心使用。')
add_h2(doc, '1.3 目标用户与核心价值')
add_body(doc, '目标用户是不熟悉智能手机操作的老年人及其家属。核心价值体现在两个方面：一是“降门槛”，通过大字、语音播报和大按钮让老人敢用、会用；二是“保安全”，防止老人误点广告、误下载、误退出，让家属更放心。')

add_h1(doc, '2 需求分析')
add_h2(doc, '2.1 用户痛点')
add_body(doc, '（1）字体小、图标密，老人看不清、点不准；（2）广告与诱导下载多，老人容易误点、误装软件；（3）误触退出后找不到回来的入口；（4）忘记吃药、漏接来电。')
add_h2(doc, '2.2 功能需求概述')
add_body(doc, '针对上述痛点，安心桌面提供六大类功能：大字首页、常用功能卡片（打电话、手电筒、看消息、问 AI、吃药提醒、设置）、语音播报、防退出锁、防广告拦截、AI 对话，覆盖老年人日常使用的主要场景。')

add_h1(doc, '3 功能设计')
add_h2(doc, '3.1 大字首页')
add_body(doc, '首页采用超大数字时钟（72sp）与日期，点击可播报时间，整点自动报时，配问候语与 2×3 大卡片导航，信息一目了然。')
add_h2(doc, '3.2 打电话')
add_body(doc, '以联系人照片卡片形式拨号，拨号前弹出防误触确认框，并语音播报“打电话给×××，确定吗？”，避免误拨。')
add_h2(doc, '3.3 手电筒')
add_body(doc, '一键开关手电筒，图标随状态变化（关闭为灰色、开启为亮黄色并带光线），夜间照明直观易用。')
add_h2(doc, '3.4 看消息')
add_body(doc, '监听系统通知，朗读微信、短信消息，未读消息以加粗红点提示，老人无需主动查看即可知晓。')
add_h2(doc, '3.5 问 AI')
add_body(doc, '“AI 小安”采用气泡式对话界面，老人按住说话即可提问，接入云端大模型，满足信息查询与日常陪伴需求。')
add_h2(doc, '3.6 吃药提醒')
add_body(doc, '支持多选时间胶囊设置，到点以语音和通知双重提醒，帮助老人按时服药。')
add_h2(doc, '3.7 来电播报')
add_body(doc, '来电时语音播报联系人姓名（通讯录命中）或“陌生号码给您来电了”，让老人未看屏幕即可判断来电。')
add_h2(doc, '3.8 防退出锁')
add_body(doc, '当老人按 Home 键或上滑退回系统桌面时，应用自动拉回安心桌面；需长按退出按钮并二次确认才能退出，从根本上防止误触退出。')
add_h2(doc, '3.9 防广告 / 防误下载')
add_body(doc, '应用实时监测页面文字，命中诱导词（如“立即下载”“领红包”“中奖”）时弹出大字确认层，默认“不装”，防止老人误装软件。')

add_h1(doc, '4 界面（原型）设计')
add_h2(doc, '4.1 设计原则')
add_body(doc, '大字：核心文字 22sp 以上，时钟达 72sp；高对比：深色文字配浅色背景，黑白灰为主，关键按钮使用红绿语义色；少而精：首页仅设 6 个功能卡片，减少选择负担；图形化：图标配合文字，降低识字门槛。')
add_h2(doc, '4.2 首页')
add_body(doc, '首页自上而下为：右上角退出图标、问候语、超大时钟与日期、2×3 彩色卡通图标卡片，下方下滑列出常用应用。整体留白充足，层级清晰。')
add_h2(doc, '4.3 常用功能页')
add_body(doc, '打电话、看消息、问 AI、吃药提醒、设置等页面统一采用“顶部返回箭头 + 卡片式内容”布局，字号与按钮尺寸均放大，降低误操作概率。')
add_h2(doc, '4.4 首次设置与拦截确认')
add_body(doc, '首次设置页采用卡片式列表（左侧图标 + 标题说明 + 右侧状态），集中引导 7 项权限；广告拦截确认层采用黄色盾牌警示图标 + 大字标题 + 红绿双按钮，状态清晰易辨。')

add_h1(doc, '5 演示视频')
add_h2(doc, '5.1 演示脚本')
add_body(doc, '视频按“启动应用 → 大字首页与报时 → 打电话防误触 → 手电筒开关 → 语音朗读消息 → 问 AI → 吃药提醒 → 防退出锁演示 → 广告拦截演示”的顺序展开，突出大字、语音与安全防护三大亮点。')
add_h2(doc, '5.2 视频制作说明')
add_body(doc, '建议时长 3 分钟以内，采用真机录屏并配语音讲解与字幕，各功能模块分段展示，片头片尾标注项目名称“安心桌面”。')

doc.save(r'D:\AccessiblePhone\安心桌面软件文档.docx')
print('OK')
