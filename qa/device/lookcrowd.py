from look import *

prepare()
safely("빠르기", speed)
safely("대화 목록이 빈 폰", lost_threads)
safely("대화 목록이 빈 폰의 빠르기", quick, "대화 목록이 비어도")
over()
